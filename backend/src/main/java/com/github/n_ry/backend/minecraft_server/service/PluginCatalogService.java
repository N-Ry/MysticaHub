package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.Version;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.VersionFile;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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

    private final ModrinthClient modrinth;
    private final PluginService plugins;
    private final WorldLocator worldLocator;

    public PluginCatalogService(ModrinthClient modrinth, PluginService plugins, WorldLocator worldLocator) {
        this.modrinth = modrinth;
        this.plugins = plugins;
        this.worldLocator = worldLocator;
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
        Set<String> ids = new LinkedHashSet<>(versionIds == null ? List.of() : versionIds);
        if (ids.isEmpty() || ids.size() > MAX_DEPENDENCIES + 1) throw noCompatibleVersion();
        if (!plugins.isSupported()) {
            throw new WorldTaskException(WorldErrorCode.PLUGINS_UNSUPPORTED, "Paper 系のサーバーではないため、プラグインを使えません");
        }

        String gameVersion = serverVersion();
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
            plugins.addAll(parts);
        } finally {
            for (Path part : parts.values()) Files.deleteIfExists(part);
        }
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
        List<String> hashes = new ArrayList<>();
        for (Path jar : plugins.jars()) hashes.add(sha1(jar));
        return modrinth.versionsBySha1(hashes).values().stream()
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
