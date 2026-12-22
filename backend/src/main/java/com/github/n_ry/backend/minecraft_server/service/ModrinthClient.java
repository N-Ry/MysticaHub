package com.github.n_ry.backend.minecraft_server.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Modrinth の API（v2）。読み取りだけなので認証は使わない。
 * Modrinth は利用者を見分けられる User-Agent を求めており、無いと遮断されることがある
 */
@Component
public class ModrinthClient {
    private static final Logger log = LoggerFactory.getLogger(ModrinthClient.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration API_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(2);
    /** 想定外に大きな応答でメモリを使い切らないための上限 */
    private static final int MAX_API_BYTES = 8 * 1024 * 1024;
    /** ダウンロード先は Modrinth の配布用のホストだけに限る */
    private static final Set<String> DOWNLOAD_HOSTS = Set.of("cdn.modrinth.com");
    /** Modrinth のプロジェクトとバージョンの ID（base62） */
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9]{1,32}");
    private static final Pattern SHA512 = Pattern.compile("[0-9a-f]{128}");

    private final String apiUrl;
    private final String userAgent;
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            // 許可したホスト以外へ連れて行かれないよう、リダイレクトはたどらない
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public ModrinthClient(@Value("${modrinth.api-url}") String apiUrl,
                          @Value("${external.user-agent}") String userAgent,
                          ObjectMapper mapper) {
        this.apiUrl = apiUrl;
        this.userAgent = userAgent;
        this.mapper = mapper;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SearchResult(List<Hit> hits, @JsonProperty("total_hits") int totalHits) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Hit(@JsonProperty("project_id") String projectId, String slug, String title, String description,
                      String author, @JsonProperty("icon_url") String iconUrl, long downloads) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Project(String id, String slug, String title, String description,
                          @JsonProperty("icon_url") String iconUrl) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Version(String id, @JsonProperty("project_id") String projectId, String name,
                          @JsonProperty("version_number") String versionNumber,
                          @JsonProperty("version_type") String versionType,
                          List<String> loaders, @JsonProperty("game_versions") List<String> gameVersions,
                          @JsonProperty("date_published") String datePublished,
                          List<VersionFile> files, List<Dependency> dependencies) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record VersionFile(String url, String filename, boolean primary, long size, Map<String, String> hashes) {}

    /** @param dependencyType required / optional / incompatible / embedded */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dependency(@JsonProperty("project_id") String projectId, @JsonProperty("version_id") String versionId,
                             @JsonProperty("dependency_type") String dependencyType) {}

    /** @param facets 外側のリストは「かつ」、内側は「または」 */
    public SearchResult search(String query, List<List<String>> facets, int offset, int limit) throws IOException {
        String path = "/search?query=" + encode(query) + "&facets=" + encode(json(facets))
                + "&offset=" + offset + "&limit=" + limit;
        return get(path, new TypeReference<>() {});
    }

    public Project project(String id) throws IOException {
        return get("/project/" + id(id), new TypeReference<>() {});
    }

    public List<Project> projects(Collection<String> ids) throws IOException {
        if (ids.isEmpty()) return List.of();
        return get("/projects?ids=" + encode(json(ids.stream().map(ModrinthClient::id).toList())), new TypeReference<>() {});
    }

    /** @param gameVersion null なら Minecraft の版で絞り込まない */
    public List<Version> versions(String projectId, List<String> loaders, String gameVersion) throws IOException {
        String path = "/project/" + id(projectId) + "/version?include_changelog=false&loaders=" + encode(json(loaders));
        if (gameVersion != null) path += "&game_versions=" + encode(json(List.of(gameVersion)));
        return get(path, new TypeReference<>() {});
    }

    public Version version(String id) throws IOException {
        return get("/version/" + id(id), new TypeReference<>() {});
    }

    /** @return sha1 ごとの、そのファイルを含むバージョン。Modrinth に無いものは含まない */
    public Map<String, Version> versionsBySha1(Collection<String> sha1s) throws IOException {
        if (sha1s.isEmpty()) return Map.of();
        return post("/version_files", Map.of("hashes", List.copyOf(sha1s), "algorithm", "sha1"));
    }

    private Map<String, Version> post(String path, Object body) throws IOException {
        HttpRequest request = request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
        return parse(send(request), new TypeReference<>() {});
    }

    /**
     * sha1 ごとの、条件に合う一番新しいバージョン。今のものが一番新しければ、今のものが返る。
     *
     * @param gameVersion  null なら Minecraft の版で絞り込まない
     * @param versionTypes release / beta / alpha
     */
    public Map<String, Version> latestVersionsBySha1(Collection<String> sha1s, List<String> loaders, String gameVersion,
                                                     List<String> versionTypes) throws IOException {
        if (sha1s.isEmpty()) return Map.of();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("hashes", List.copyOf(sha1s));
        body.put("algorithm", "sha1");
        body.put("loaders", loaders);
        if (gameVersion != null) body.put("game_versions", List.of(gameVersion));
        body.put("version_types", versionTypes);
        return post("/version_files/update", body);
    }

    /**
     * ファイルを target に書き出し、Modrinth の示す大きさと sha512 に合うか確かめる。
     *
     * @param maxBytes これより大きいものは受け取らない
     */
    public void download(VersionFile file, Path target, long maxBytes) throws IOException {
        URI uri;
        try {
            uri = URI.create(file.url());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw unavailable();
        }
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !DOWNLOAD_HOSTS.contains(uri.getHost())
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
            log.warn("Modrinth が許可していないホストのファイルを示しました: {}", uri.getHost());
            throw unavailable();
        }
        String expected = file.hashes() == null ? null : file.hashes().get("sha512");
        if (expected == null || !SHA512.matcher(expected).matches()) throw mismatch();
        if (file.size() <= 0 || file.size() > maxBytes) {
            throw new WorldTaskException(WorldErrorCode.TOO_LARGE, "ファイルが大きすぎます");
        }

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(DOWNLOAD_TIMEOUT)
                .header("User-Agent", userAgent)
                .GET()
                .build();
        HttpResponse<InputStream> response = exchange(request);
        MessageDigest digest = sha512();
        long total = 0;
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
            if (response.statusCode() != 200) throw unavailable();
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                // 示された大きさを超えたら、残りは読まずに打ち切る
                if (total > file.size()) throw mismatch();
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        if (total != file.size() || !HexFormat.of().formatHex(digest.digest()).equals(expected)) throw mismatch();
    }

    private <T> T get(String path, TypeReference<T> type) throws IOException {
        return parse(send(request(path).GET().build()), type);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(apiUrl + path))
                .timeout(API_TIMEOUT)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json");
    }

    private byte[] send(HttpRequest request) throws IOException {
        HttpResponse<InputStream> response = exchange(request);
        try (InputStream in = response.body()) {
            int status = response.statusCode();
            // 存在しない ID は、使えるバージョンが無いものとして扱う
            if (status == 404) throw noCompatibleVersion();
            if (status != 200) {
                log.warn("Modrinth の API が {} を返しました", status);
                throw unavailable();
            }
            byte[] body = in.readNBytes(MAX_API_BYTES + 1);
            if (body.length > MAX_API_BYTES) throw unavailable();
            return body;
        }
    }

    private HttpResponse<InputStream> exchange(HttpRequest request) throws IOException {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException e) {
            log.warn("Modrinth に接続できません: {}", e.toString());
            throw unavailable();
        }
    }

    <T> T parse(byte[] body, TypeReference<T> type) {
        try {
            T value = mapper.readValue(body, type);
            if (value == null) throw unavailable();
            return value;
        } catch (JacksonException e) {
            throw unavailable();
        }
    }

    private String json(Object value) {
        return mapper.writeValueAsString(value);
    }

    /** 画面から受け取った ID を URL に入れる前に、形を確かめる */
    static String id(String id) {
        if (id == null || !ID.matcher(id).matches()) throw noCompatibleVersion();
        return id;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static MessageDigest sha512() {
        try {
            return MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static WorldTaskException unavailable() {
        return new WorldTaskException(WorldErrorCode.CATALOG_UNAVAILABLE, "Modrinth を利用できません");
    }

    private static WorldTaskException noCompatibleVersion() {
        return new WorldTaskException(WorldErrorCode.NO_COMPATIBLE_VERSION, "使えるバージョンが見つかりません");
    }

    private static WorldTaskException mismatch() {
        return new WorldTaskException(WorldErrorCode.DOWNLOAD_MISMATCH, "ダウンロードしたファイルが一致しません");
    }
}
