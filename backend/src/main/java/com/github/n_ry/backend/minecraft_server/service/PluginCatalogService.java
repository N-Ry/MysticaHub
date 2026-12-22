package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.Version;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.VersionFile;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Modrinth でプラグインを探し、このサーバーで使えるバージョンを入れる。
 * 画面からは ID だけを受け取り、ダウンロード先の URL は必ず Modrinth の応答から決める
 */
@Service
public class PluginCatalogService {
    /** Paper は Bukkit・Spigot 向けのプラグインもそのまま読み込める */
    static final List<String> LOADERS = List.of("paper", "spigot", "bukkit");
    static final int PAGE_SIZE = 20;
    /** Modrinth は offset が大きすぎる検索を受け付けないため、たどれるページに上限を設ける */
    private static final int MAX_PAGE = 49;
    private static final int MAX_QUERY_LENGTH = 100;
    /** 依存をたどりすぎて Modrinth への問い合わせが膨らまないようにする */
    static final int MAX_DEPENDENCIES = 20;
    /** 手動のアップロードと同じ上限 */
    static final long MAX_FILE_BYTES = 100L * 1024 * 1024;
    private static final String ICON_HOST = "cdn.modrinth.com";
    /** 押すたびに Modrinth へ問い合わせないよう、jar が変わらない間は結果を使い回す */
    static final Duration UPDATE_CACHE_TTL = Duration.ofHours(1);
    private static final List<String> STABLE = List.of("release");
    private static final List<String> ANY_TYPE = List.of("release", "beta", "alpha");

    private final ModrinthClient modrinth;
    private final PluginService plugins;
    private final WorldLocator worldLocator;
    private final Clock clock;

    /** jar の「名前:大きさ:更新日時」ごとの sha1。大きな jar を毎回読み直さないため */
    private final Map<String, String> sha1Cache = new ConcurrentHashMap<>();
    private CachedUpdates cachedUpdates;

    private record CachedUpdates(Map<String, String> hashes, String gameVersion, Instant checkedAt,
                                 PluginCatalog.UpdateCheck result) {}

    @Autowired
    public PluginCatalogService(ModrinthClient modrinth, PluginService plugins, WorldLocator worldLocator) {
        this(modrinth, plugins, worldLocator, Clock.systemUTC());
    }

    PluginCatalogService(ModrinthClient modrinth, PluginService plugins, WorldLocator worldLocator, Clock clock) {
        this.modrinth = modrinth;
        this.plugins = plugins;
        this.worldLocator = worldLocator;
        this.clock = clock;
    }

    public PluginCatalog.SearchResult search(String query, int page) throws IOException {
        String gameVersion = serverVersion();
        List<List<String>> facets = new ArrayList<>();
        facets.add(List.of("project_type:plugin"));
        // Modrinth はローダーをカテゴリーとして扱う
        facets.add(LOADERS.stream().map(loader -> "categories:" + loader).toList());
        if (gameVersion != null) facets.add(List.of("versions:" + gameVersion));

        String text = query == null ? "" : query.strip();
        if (text.length() > MAX_QUERY_LENGTH) text = text.substring(0, MAX_QUERY_LENGTH);
        int offset = Math.clamp(page, 0, MAX_PAGE) * PAGE_SIZE;

        ModrinthClient.SearchResult result = modrinth.search(text, facets, offset, PAGE_SIZE);
        List<PluginCatalog.Project> hits = result.hits() == null ? List.of() : result.hits().stream()
                .map(hit -> new PluginCatalog.Project(hit.projectId(), hit.slug(), hit.title(), hit.description(),
                        hit.author(), icon(hit.iconUrl()), hit.downloads()))
                .toList();
        return new PluginCatalog.SearchResult(gameVersion, result.totalHits(), PAGE_SIZE, hits);
    }

    /** このサーバーで使えるバージョンを、新しいものから返す */
    public List<PluginCatalog.Version> versions(String projectId) throws IOException {
        String gameVersion = serverVersion();
        return modrinth.versions(projectId, LOADERS, gameVersion).stream()
                .filter(version -> isCompatible(version, gameVersion))
                .map(PluginCatalogService::toVersion)
                .toList();
    }

    /** 入れる前に、一緒に入れる必須の依存を調べる */
    public PluginCatalog.InstallPlan plan(String versionId) throws IOException {
        String gameVersion = serverVersion();
        Version target = requireCompatible(modrinth.version(versionId), gameVersion);

        Set<String> installedProjects = installedProjects();
        Set<String> installedNames = plugins.installedNames().stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        Map<String, Version> resolved = resolveDependencies(target, gameVersion, installedProjects);
        Set<String> ids = new LinkedHashSet<>(resolved.keySet());
        ids.add(target.projectId());
        Map<String, ModrinthClient.Project> projects = modrinth.projects(ids).stream()
                .collect(Collectors.toMap(ModrinthClient.Project::id, Function.identity(), (a, b) -> a));

        List<PluginCatalog.Dependency> dependencies = new ArrayList<>();
        resolved.forEach((projectId, version) -> {
            ModrinthClient.Project project = projects.get(projectId);
            boolean installed = installedProjects.contains(projectId) || isInstalledByName(project, installedNames);
            dependencies.add(new PluginCatalog.Dependency(toProject(project, projectId),
                    version == null ? null : toVersion(version), installed));
        });
        return new PluginCatalog.InstallPlan(gameVersion, toProject(projects.get(target.projectId()), target.projectId()),
                toVersion(target), dependencies);
    }

    /**
     * 選んだバージョンをすべてダウンロードして確かめてから、まとめて置く。
     * 途中で失敗したときは、何も置かない
     */
    public void install(Collection<String> versionIds) throws IOException {
        Map<String, Path> parts = stage(versionIds, serverVersion());
        try {
            plugins.addAll(parts);
        } finally {
            deleteParts(parts);
        }
    }

    /**
     * 選んだバージョンをすべてダウンロードして確かめ、一時ファイルとして用意する。置くのは呼び出し側で、
     * 置き終えたら（失敗しても）{@link #deleteParts} で片付ける。ここで失敗したときは、ここで片付ける
     *
     * @param gameVersion 使えるかを確かめる Minecraft の版。null なら確かめない
     * @return 置くときのファイル名と、その一時ファイル
     */
    Map<String, Path> stage(Collection<String> versionIds, String gameVersion) throws IOException {
        Set<String> ids = new LinkedHashSet<>(versionIds == null ? List.of() : versionIds);
        if (ids.isEmpty() || ids.size() > MAX_DEPENDENCIES + 1) throw noCompatibleVersion();
        if (!plugins.isSupported()) {
            throw new WorldTaskException(WorldErrorCode.PLUGINS_UNSUPPORTED, "Paper 系のサーバーではないため、プラグインを使えません");
        }

        List<VersionFile> files = new ArrayList<>();
        for (String id : ids) {
            files.add(jarOf(requireCompatible(modrinth.version(id), gameVersion)));
        }
        long total = 0;
        for (VersionFile file : files) {
            if (file.size() <= 0 || file.size() > MAX_FILE_BYTES) {
                throw new WorldTaskException(WorldErrorCode.TOO_LARGE, "ファイルが大きすぎます");
            }
            total += file.size();
        }
        WorldTaskRunner.requireSpace(worldLocator.dataDir(), total);

        Map<String, Path> parts = new LinkedHashMap<>();
        try {
            for (VersionFile file : files) {
                if (parts.containsKey(file.filename())) {
                    throw new WorldTaskException(WorldErrorCode.INVALID_PLUGIN, "同じ名前のファイルが含まれています");
                }
                Path part = plugins.createPart();
                parts.put(file.filename(), part);
                modrinth.download(file, part, MAX_FILE_BYTES);
            }
            return parts;
        } catch (IOException | RuntimeException e) {
            deleteParts(parts);
            throw e;
        }
    }

    static void deleteParts(Map<String, Path> parts) throws IOException {
        for (Path part : parts.values()) Files.deleteIfExists(part);
    }

    /**
     * 入っているプラグインが、別の Minecraft の版で使えるかを調べる（バージョンを切り替える前）。
     * Modrinth から入れたものは、その版で使える最新のバージョンも示す
     */
    public List<PluginCatalog.Compatibility> compatibility(String gameVersion) throws IOException {
        Map<String, String> hashes = hashes();
        Map<String, Version> current = modrinth.versionsBySha1(hashes.values());
        List<String> stable = new ArrayList<>();
        List<String> unstable = new ArrayList<>();
        current.forEach((hash, version) -> ("release".equals(version.versionType()) ? stable : unstable).add(hash));
        Map<String, Version> latest = new HashMap<>(modrinth.latestVersionsBySha1(stable, LOADERS, gameVersion, STABLE));
        latest.putAll(modrinth.latestVersionsBySha1(unstable, LOADERS, gameVersion, ANY_TYPE));

        Set<String> projectIds = current.values().stream().map(Version::projectId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, ModrinthClient.Project> projects = modrinth.projects(projectIds).stream()
                .collect(Collectors.toMap(ModrinthClient.Project::id, Function.identity(), (a, b) -> a));

        List<PluginCatalog.Compatibility> result = new ArrayList<>();
        for (Path jar : plugins.jars()) {
            String file = jar.getFileName().toString();
            String hash = hashes.get(file);
            Version version = hash == null ? null : current.get(hash);
            String name = plugins.nameOf(jar);
            if (version == null || version.projectId() == null) {
                result.add(new PluginCatalog.Compatibility(file, name, null, null, null,
                        PluginCatalog.Compatibility.Status.UNKNOWN));
                continue;
            }
            Version target = latest.get(hash);
            boolean usable = target != null && Objects.equals(target.projectId(), version.projectId())
                    && isCompatible(target, gameVersion);
            PluginCatalog.Compatibility.Status status = !usable ? PluginCatalog.Compatibility.Status.NONE
                    : Objects.equals(target.id(), version.id()) ? PluginCatalog.Compatibility.Status.COMPATIBLE
                    : PluginCatalog.Compatibility.Status.UPDATE;
            result.add(new PluginCatalog.Compatibility(file, name,
                    toProject(projects.get(version.projectId()), version.projectId()), version.versionNumber(),
                    status == PluginCatalog.Compatibility.Status.UPDATE ? toVersion(target) : null, status));
        }
        return result;
    }

    /**
     * Modrinth から入れた jar（ファイルが Modrinth のものと一致するもの）の更新を探す。
     * 安定版を使っているものには安定版だけを、ベータ版などを使っているものにはそれも含めて示す
     */
    public synchronized PluginCatalog.UpdateCheck updates() throws IOException {
        String gameVersion = serverVersion();
        Map<String, String> hashes = hashes();
        CachedUpdates cached = cachedUpdates;
        if (cached != null && cached.hashes().equals(hashes) && Objects.equals(cached.gameVersion(), gameVersion)
                && cached.checkedAt().plus(UPDATE_CACHE_TTL).isAfter(clock.instant())) {
            return cached.result();
        }

        Map<String, Version> current = modrinth.versionsBySha1(hashes.values());
        List<String> stable = new ArrayList<>();
        List<String> unstable = new ArrayList<>();
        current.forEach((hash, version) -> ("release".equals(version.versionType()) ? stable : unstable).add(hash));
        Map<String, Version> latest = new HashMap<>(modrinth.latestVersionsBySha1(stable, LOADERS, gameVersion, STABLE));
        latest.putAll(modrinth.latestVersionsBySha1(unstable, LOADERS, gameVersion, ANY_TYPE));

        Set<String> projectIds = current.values().stream().map(Version::projectId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, ModrinthClient.Project> projects = modrinth.projects(projectIds).stream()
                .collect(Collectors.toMap(ModrinthClient.Project::id, Function.identity(), (a, b) -> a));

        List<PluginCatalog.Update> updates = new ArrayList<>();
        hashes.forEach((file, hash) -> {
            Version version = current.get(hash);
            if (version == null || version.projectId() == null) return;
            Version newer = latest.get(hash);
            boolean hasUpdate = newer != null && !Objects.equals(newer.id(), version.id())
                    && Objects.equals(newer.projectId(), version.projectId()) && isCompatible(newer, gameVersion);
            updates.add(new PluginCatalog.Update(file, toProject(projects.get(version.projectId()), version.projectId()),
                    version.versionNumber(), hasUpdate ? toVersion(newer) : null));
        });

        PluginCatalog.UpdateCheck result = new PluginCatalog.UpdateCheck(gameVersion, List.copyOf(updates));
        cachedUpdates = new CachedUpdates(hashes, gameVersion, clock.instant(), result);
        return result;
    }

    /** @return jar の名前ごとの sha1（名前の順） */
    private Map<String, String> hashes() throws IOException {
        Map<String, String> hashes = new LinkedHashMap<>();
        Set<String> keys = new HashSet<>();
        for (Path jar : plugins.jars()) {
            String file = jar.getFileName().toString();
            String key = file + ":" + Files.size(jar) + ":" + Files.getLastModifiedTime(jar).toMillis();
            keys.add(key);
            String hash = sha1Cache.get(key);
            if (hash == null) {
                hash = sha1(jar);
                sha1Cache.put(key, hash);
            }
            hashes.put(file, hash);
        }
        // 消えた jar の分は捨てる
        sha1Cache.keySet().retainAll(keys);
        return hashes;
    }

    /**
     * 必須の依存を、依存の依存までたどる。すでに入っているものの先はたどらない。
     *
     * @return プロジェクトの ID ごとの、一緒に入れるバージョン（使えるものが無ければ null）
     */
    private Map<String, Version> resolveDependencies(Version target, String gameVersion, Set<String> installedProjects)
            throws IOException {
        Map<String, Version> resolved = new LinkedHashMap<>();
        Set<String> visited = new HashSet<>(Set.of(target.projectId()));
        Deque<Version> queue = new ArrayDeque<>(List.of(target));

        while (!queue.isEmpty()) {
            Version current = queue.poll();
            if (current.dependencies() == null) continue;
            for (ModrinthClient.Dependency dependency : current.dependencies()) {
                if (!"required".equals(dependency.dependencyType())) continue;
                if (resolved.size() >= MAX_DEPENDENCIES) return resolved;

                String projectId = dependency.projectId();
                Version chosen = null;
                if (dependency.versionId() != null) {
                    Version pinned = findVersion(dependency.versionId());
                    if (pinned != null) {
                        projectId = pinned.projectId();
                        if (isCompatible(pinned, gameVersion)) chosen = pinned;
                    }
                }
                if (projectId == null || !visited.add(projectId)) continue;
                if (chosen == null) chosen = latest(projectId, gameVersion);

                resolved.put(projectId, chosen);
                if (chosen != null && !installedProjects.contains(projectId)) queue.add(chosen);
            }
        }
        return resolved;
    }

    /** 安定版を優先し、無ければ一番新しいもの */
    private Version latest(String projectId, String gameVersion) throws IOException {
        List<Version> versions;
        try {
            versions = modrinth.versions(projectId, LOADERS, gameVersion);
        } catch (WorldTaskException e) {
            if (e.getCode() == WorldErrorCode.NO_COMPATIBLE_VERSION) return null;
            throw e;
        }
        List<Version> compatible = versions.stream().filter(version -> isCompatible(version, gameVersion)).toList();
        return compatible.stream().filter(version -> "release".equals(version.versionType())).findFirst()
                .orElse(compatible.isEmpty() ? null : compatible.getFirst());
    }

    private Version findVersion(String id) throws IOException {
        try {
            return modrinth.version(id);
        } catch (WorldTaskException e) {
            if (e.getCode() == WorldErrorCode.NO_COMPATIBLE_VERSION) return null;
            throw e;
        }
    }

    /** jar の sha1 を Modrinth に照らし、Modrinth から入れたものを見分ける */
    private Set<String> installedProjects() throws IOException {
        return modrinth.versionsBySha1(hashes().values()).values().stream()
                .map(Version::projectId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /** 手動で入れたものは Modrinth のファイルと一致しないため、名前でも見る */
    private static boolean isInstalledByName(ModrinthClient.Project project, Set<String> installedNames) {
        if (project == null) return false;
        return Stream.of(project.slug(), project.title())
                .filter(Objects::nonNull)
                .map(name -> name.replace(' ', '_').toLowerCase(Locale.ROOT))
                .anyMatch(installedNames::contains);
    }

    private Version requireCompatible(Version version, String gameVersion) {
        if (!isCompatible(version, gameVersion)) throw noCompatibleVersion();
        return version;
    }

    /** @param gameVersion null なら Minecraft の版は確かめない */
    static boolean isCompatible(Version version, String gameVersion) {
        if (version == null || version.projectId() == null || version.loaders() == null) return false;
        if (version.loaders().stream().noneMatch(LOADERS::contains)) return false;
        if (gameVersion != null && (version.gameVersions() == null || !version.gameVersions().contains(gameVersion))) {
            return false;
        }
        return findJar(version) != null;
    }

    private static VersionFile jarOf(Version version) {
        VersionFile file = findJar(version);
        if (file == null) throw noCompatibleVersion();
        return file;
    }

    /** 主なファイルを優先する。jar でないもの（ソースの zip など）は使わない */
    private static VersionFile findJar(Version version) {
        if (version.files() == null) return null;
        List<VersionFile> jars = version.files().stream()
                .filter(file -> file.filename() != null && file.filename().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .toList();
        return jars.stream().filter(VersionFile::primary).findFirst().orElse(jars.isEmpty() ? null : jars.getFirst());
    }

    private static PluginCatalog.Version toVersion(Version version) {
        VersionFile file = findJar(version);
        return new PluginCatalog.Version(version.id(), version.name(), version.versionNumber(), version.versionType(),
                version.datePublished(), file == null ? null : file.filename(), file == null ? 0 : file.size());
    }

    private static PluginCatalog.Project toProject(ModrinthClient.Project project, String id) {
        if (project == null) return new PluginCatalog.Project(id, null, id, null, null, null, 0);
        return new PluginCatalog.Project(project.id(), project.slug(), project.title(), project.description(),
                null, icon(project.iconUrl()), 0);
    }

    /** 利用者のブラウザがほかのホストへ通信しないよう、Modrinth の配布用ホストのものだけを返す */
    static String icon(String url) {
        if (url == null) return null;
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && ICON_HOST.equals(uri.getHost()) ? url : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** level.dat に残る、最後に保存した Minecraft の版。ワールドがまだ無ければ null */
    String serverVersion() {
        try {
            return WorldVersion.of(WorldSnapshot.levelData(worldLocator.worldDir())).name();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String sha1(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static WorldTaskException noCompatibleVersion() {
        return new WorldTaskException(WorldErrorCode.NO_COMPATIBLE_VERSION, "使えるバージョンが見つかりません");
    }
}
