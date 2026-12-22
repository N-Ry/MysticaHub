package com.github.n_ry.backend.minecraft_server.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leaf の配布元（GitHub の Releases）。Minecraft のバージョンごとに 1 つのリリースがあり、
 * そのバージョンの最新のビルドの jar が 1 つ付いている
 */
@Component
public class LeafClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(LeafClient.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration API_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(5);
    /** GitHub の API は認証なしだと 1 時間に 60 回までのため、一覧はしばらく使い回す */
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final int MAX_API_BYTES = 8 * 1024 * 1024;

    private static final Pattern TAG = Pattern.compile("ver-(\\d+(?:\\.\\d+)+)");
    private static final Pattern ASSET = Pattern.compile("leaf-(\\d+(?:\\.\\d+)+)-(\\d+)\\.jar");
    private static final Pattern SHA256 = Pattern.compile("sha256:([0-9a-f]{64})");
    /** ダウンロードは GitHub のリリースのページから、ファイルの配布用のホストへ転送される */
    private static final String DOWNLOAD_HOST = "github.com";
    private static final Set<String> ASSET_HOSTS =
            Set.of("release-assets.githubusercontent.com", "objects.githubusercontent.com");

    private final String releasesUrl;
    private final String downloadPrefix;
    private final String userAgent;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            // 転送先は確かめてから自分でたどる
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private List<Release> cached;
    private Instant cachedAt;

    @Autowired
    public LeafClient(@Value("${leaf.repository}") String repository,
                      @Value("${external.user-agent}") String userAgent,
                      ObjectMapper mapper) {
        this("https://api.github.com/repos/" + repository + "/releases?per_page=100",
                "/" + repository + "/releases/download/", userAgent, mapper, Clock.systemUTC());
    }

    LeafClient(String releasesUrl, String downloadPrefix, String userAgent, ObjectMapper mapper, Clock clock) {
        this.releasesUrl = releasesUrl;
        this.downloadPrefix = downloadPrefix;
        this.userAgent = userAgent;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * @param minecraftVersion 「26.3」のような Minecraft のバージョン
     * @param build            Leaf のビルドの番号
     * @param sha256           GitHub が示す、ファイルのハッシュ
     */
    public record Release(String minecraftVersion, int build, String fileName, long size, String sha256,
                          String url, Instant publishedAt) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubRelease(@JsonProperty("tag_name") String tagName, boolean draft, boolean prerelease,
                         @JsonProperty("published_at") Instant publishedAt, List<GitHubAsset> assets) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubAsset(String name, long size, String digest,
                       @JsonProperty("browser_download_url") String url) {}

    /** 正式なリリースだけを、Minecraft のバージョンの新しい順に返す */
    public synchronized List<Release> releases() throws IOException {
        if (cached != null && cachedAt.plus(CACHE_TTL).isAfter(clock.instant())) return cached;

        HttpRequest request = HttpRequest.newBuilder(URI.create(releasesUrl))
                .timeout(API_TIMEOUT)
                .header("User-Agent", userAgent)
                .header("Accept", "application/vnd.github+json")
                .GET()
                .build();
        HttpResponse<InputStream> response = exchange(request);
        byte[] body;
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) {
                LOGGER.warn("Leaf のリリースの一覧で {} が返りました", response.statusCode());
                throw unavailable();
            }
            body = in.readNBytes(MAX_API_BYTES + 1);
        }
        if (body.length > MAX_API_BYTES) throw unavailable();

        cached = parse(body);
        cachedAt = clock.instant();
        return cached;
    }

    public Release find(String minecraftVersion) throws IOException {
        return releases().stream()
                .filter(release -> release.minecraftVersion().equals(minecraftVersion))
                .findFirst()
                .orElseThrow(() -> new WorldTaskException(WorldErrorCode.INVALID_SERVER_JAR, "そのバージョンの Leaf はありません"));
    }

    List<Release> parse(byte[] body) {
        List<GitHubRelease> releases;
        try {
            releases = mapper.readValue(body, new TypeReference<>() {});
        } catch (JacksonException e) {
            throw unavailable();
        }
        if (releases == null) throw unavailable();

        List<Release> result = new ArrayList<>();
        for (GitHubRelease release : releases) {
            if (release.draft() || release.prerelease() || release.tagName() == null || release.assets() == null) continue;
            Matcher tag = TAG.matcher(release.tagName());
            if (!tag.matches()) continue;

            for (GitHubAsset asset : release.assets()) {
                Matcher name = asset.name() == null ? null : ASSET.matcher(asset.name());
                Matcher digest = asset.digest() == null ? null : SHA256.matcher(asset.digest());
                // ハッシュで確かめられないものは扱わない
                if (name == null || !name.matches() || !name.group(1).equals(tag.group(1))
                        || digest == null || !digest.matches()) continue;
                result.add(new Release(tag.group(1), Integer.parseInt(name.group(2)), asset.name(), asset.size(),
                        digest.group(1), asset.url(), release.publishedAt()));
                break;
            }
        }
        result.sort(Comparator.comparing(Release::minecraftVersion, LeafClient::compareVersions).reversed());
        return List.copyOf(result);
    }

    /** jar を target に書き出し、GitHub の示す大きさと sha256 に合うか確かめる */
    public void download(Release release, Path target, long maxBytes) throws IOException {
        if (release.size() <= 0 || release.size() > maxBytes) {
            throw new WorldTaskException(WorldErrorCode.TOO_LARGE, "ファイルが大きすぎます");
        }
        URI first = requireHost(release.url(), Set.of(DOWNLOAD_HOST));
        if (!first.getRawPath().startsWith(downloadPrefix)) throw unavailable();

        HttpResponse<InputStream> response = exchange(download(first));
        if (response.statusCode() / 100 == 3) {
            String location = response.headers().firstValue("Location").orElse(null);
            response.body().close();
            response = exchange(download(requireHost(location, ASSET_HOSTS)));
        }

        MessageDigest digest = sha256();
        long total = 0;
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
            if (response.statusCode() != 200) {
                LOGGER.warn("Leaf のダウンロードで {} が返りました", response.statusCode());
                throw unavailable();
            }
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > release.size()) throw mismatch();
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        if (total != release.size() || !HexFormat.of().formatHex(digest.digest()).equals(release.sha256())) {
            throw mismatch();
        }
    }

    private HttpRequest download(URI uri) {
        return HttpRequest.newBuilder(uri)
                .timeout(DOWNLOAD_TIMEOUT)
                .header("User-Agent", userAgent)
                .GET()
                .build();
    }

    /** https で、許可したホストを指すものだけを通す */
    static URI requireHost(String url, Set<String> hosts) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw unavailable();
        }
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !hosts.contains(uri.getHost())
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
            LOGGER.warn("許可していないホストへのダウンロードを断りました: {}", uri.getHost());
            throw unavailable();
        }
        return uri;
    }

    private HttpResponse<InputStream> exchange(HttpRequest request) throws IOException {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException e) {
            LOGGER.warn("Leaf の配布元に接続できません: {}", e.toString());
            throw unavailable();
        }
    }

    /** 「1.21.11」と「26.3」のような、数字を点で区切ったバージョンを比べる */
    public static int compareVersions(String a, String b) {
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int x = i < left.length ? parse(left[i]) : 0;
            int y = i < right.length ? parse(right[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int parse(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static WorldTaskException unavailable() {
        return new WorldTaskException(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, "Leaf の配布元を利用できません");
    }

    private static WorldTaskException mismatch() {
        return new WorldTaskException(WorldErrorCode.DOWNLOAD_MISMATCH, "ダウンロードしたファイルが一致しません");
    }
}
