package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.dto.ServerVersionOverview;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.LeafClient.Release;
import com.github.n_ry.backend.minecraft_server.service.ServerJarStore.JarInfo;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Minecraft の本体（Leaf）のバージョンを切り替える。サーバーの停止中のみ受け付ける。
 * 古いバージョンのものではワールドを開けないため、戻すときは切り替える直前のバックアップと一緒に戻す
 */
@Service
public class ServerVersionService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerVersionService.class);

    /** Leaf の jar は 100MB 前後。想定外に大きなものは受け取らない */
    static final long MAX_JAR_BYTES = 500L * 1024 * 1024;

    private final LeafClient leaf;
    private final ServerJarStore jars;
    private final WorldTaskRunner runner;
    private final MinecraftServerService server;
    private final WorldBackupService backups;
    private final PluginService plugins;
    private final PluginCatalogService catalog;
    private final WorldLocator worldLocator;

    public ServerVersionService(LeafClient leaf, ServerJarStore jars, WorldTaskRunner runner,
                                MinecraftServerService server, WorldBackupService backups, PluginService plugins,
                                PluginCatalogService catalog, WorldLocator worldLocator) {
        this.leaf = leaf;
        this.jars = jars;
        this.runner = runner;
        this.server = server;
        this.backups = backups;
        this.plugins = plugins;
        this.catalog = catalog;
        this.worldLocator = worldLocator;
    }

    public ServerVersionOverview overview(boolean canManage) throws IOException {
        Path currentJar = jars.current();
        JarInfo currentInfo = currentJar == null ? null : jars.info(currentJar);

        List<ServerVersionOverview.Jar> stored = new ArrayList<>();
        for (Path jar : jars.jars()) {
            JarInfo info = jars.info(jar);
            stored.add(new ServerVersionOverview.Jar(jar.getFileName().toString(),
                    info == null ? null : info.minecraftVersion(), info == null ? null : info.worldVersion(),
                    Files.size(jar), jar.equals(currentJar)));
        }
        ServerVersionOverview.Jar current = stored.stream().filter(ServerVersionOverview.Jar::current)
                .findFirst().orElse(null);

        List<ServerVersionOverview.Release> available;
        try {
            available = leaf.releases().stream()
                    .filter(release -> isNewer(release, currentInfo))
                    .map(release -> toRelease(release, currentInfo))
                    .toList();
        } catch (WorldTaskException e) {
            // 配布元に届かなくても、今の状態と前に戻す操作は使えるようにする
            available = null;
        }

        WorldVersion world;
        try {
            world = worldVersion();
        } catch (IOException e) {
            LOGGER.warn("ワールドのバージョンを読めませんでした", e);
            world = null;
        }
        return new ServerVersionOverview(current,
                world == null ? null : new ServerVersionOverview.World(world.name(), world.dataVersion()),
                Runtime.version().feature(), available, stored, lastSwitch(), isStopped(), runner.getLastResult(), canManage);
    }

    /** 切り替える前に、入っているプラグインがそのバージョンで使えるかを調べる */
    public ServerVersionOverview.Plan plan(String version) throws IOException {
        Path currentJar = jars.current();
        JarInfo currentInfo = currentJar == null ? null : jars.info(currentJar);
        Release release = requireNewer(version, currentInfo);

        List<PluginCatalog.Compatibility> compatibility;
        try {
            compatibility = plugins.isSupported() ? catalog.compatibility(release.minecraftVersion()) : List.of();
        } catch (WorldTaskException e) {
            if (e.getCode() != WorldErrorCode.CATALOG_UNAVAILABLE) throw e;
            compatibility = null;
        }
        return new ServerVersionOverview.Plan(toRelease(release, currentInfo), compatibility);
    }

    /**
     * 選んだバージョンの jar とプラグインをすべてダウンロードして確かめてから、ワールドのバックアップを取って切り替える。
     * 途中で失敗したときは、今のバージョンのまま変わらない
     *
     * @param pluginVersionIds 一緒に入れ替えるプラグインの、Modrinth のバージョン
     */
    public void startSwitch(String version, List<String> pluginVersionIds) throws IOException {
        requireStopped();
        Path currentJar = jars.current();
        JarInfo currentInfo = currentJar == null ? null : jars.info(currentJar);
        Release release = requireNewer(version, currentInfo);
        List<String> pluginIds = pluginVersionIds == null ? List.of() : List.copyOf(pluginVersionIds);

        runner.start(WorldOperation.VERSION_CHANGE, () -> {
            requireStopped();
            WorldTaskRunner.requireSpace(jars.dir(), release.size());
            Path part = jars.createPart();
            Map<String, Path> staged = Map.of();
            String rollbackId = null;
            boolean switched = false;
            try {
                runner.log("Leaf " + release.minecraftVersion() + " をダウンロードしています。");
                leaf.download(release, part, MAX_JAR_BYTES);
                requireRunnable(jars.readInfo(part), release);
                if (!pluginIds.isEmpty()) staged = catalog.stage(pluginIds, release.minecraftVersion());

                String backup = worldVersion() == null ? null : backups.backupWithinTask(WorldBackup.Type.BEFORE_VERSION_CHANGE);
                rollbackId = jars.savePlugins(plugins.jars());
                // 使われるまでは置くだけなので、先に置いておく
                jars.publish(part, release.fileName());
                if (!staged.isEmpty()) plugins.addAllWithinTask(staged);

                String from = jars.currentName();
                jars.setCurrent(release.fileName());
                switched = true;
                jars.addSwitch(new ServerJarStore.Switch(from, release.fileName(), backup, rollbackId, Instant.now()));
                runner.log("Minecraft を " + release.minecraftVersion() + "（Leaf " + release.build()
                        + "）に切り替えました。次の起動で、ワールドが新しいバージョンに変換されます。");
            } catch (Exception e) {
                if (!switched && rollbackId != null) jars.discardPlugins(rollbackId);
                throw e;
            } finally {
                Files.deleteIfExists(part);
                PluginCatalogService.deleteParts(staged);
            }
        });
    }

    /** 直前の切り替えを取り消す。ワールドは切り替える直前のバックアップに、プラグインの jar は切り替える前のものに戻る */
    public void startRollback() throws IOException {
        requireStopped();
        ServerJarStore.Switch last = jars.lastSwitch();
        if (last == null || last.from() == null) throw invalidState();
        jars.find(last.from());
        if (last.backup() != null) backups.getFile(last.backup());

        runner.start(WorldOperation.VERSION_ROLLBACK, () -> {
            requireStopped();
            if (last.backup() != null) backups.restoreWithinTask(last.backup());
            // 残したものが無いのに入れ替えると、プラグインがすべて消えてしまう
            if (jars.hasSavedPlugins(last.rollbackId())) {
                plugins.replaceJarsWithinTask(jars.savedPlugins(last.rollbackId()));
            }
            jars.setCurrent(last.from());
            jars.removeLastSwitch();
            runner.log("Minecraft を前のバージョンに戻しました。");
        });
    }

    /** 使っている jar と、前に戻すときに使う jar は消せない */
    public void deleteJar(String file) throws IOException {
        runner.runExclusively(() -> {
            Path jar = jars.find(file);
            ServerJarStore.Switch last = jars.lastSwitch();
            if (jar.equals(jars.current()) || (last != null && file.equals(last.from()))) throw invalidState();
            jars.delete(file);
            return null;
        });
    }

    private ServerVersionOverview.LastSwitch lastSwitch() {
        ServerJarStore.Switch last = jars.lastSwitch();
        if (last == null || last.from() == null) return null;
        return new ServerVersionOverview.LastSwitch(last.from(), versionOf(last.from()), versionOf(last.to()),
                last.backup(), last.at());
    }

    private String versionOf(String file) {
        try {
            JarInfo info = jars.info(jars.find(file));
            return info == null ? null : info.minecraftVersion();
        } catch (IOException e) {
            return null;
        }
    }

    /** 今より新しいバージョンか、同じバージョンの別のビルドだけを選べる */
    private Release requireNewer(String version, JarInfo current) throws IOException {
        Release release = leaf.find(version);
        if (!isNewer(release, current)) {
            throw new WorldTaskException(WorldErrorCode.DOWNGRADE_NOT_ALLOWED, "今より古いバージョンには切り替えられません");
        }
        return release;
    }

    private static boolean isNewer(Release release, JarInfo current) {
        if (current == null) return true;
        int order = LeafClient.compareVersions(release.minecraftVersion(), current.minecraftVersion());
        return order > 0 || (order == 0 && !release.sha256().equals(current.sha256()));
    }

    private static ServerVersionOverview.Release toRelease(Release release, JarInfo current) {
        boolean sameVersion = current != null && release.minecraftVersion().equals(current.minecraftVersion());
        return new ServerVersionOverview.Release(release.minecraftVersion(), release.build(), release.fileName(),
                release.size(), release.publishedAt(), sameVersion);
    }

    /** ダウンロードした jar が、このサーバーとワールドで動かせるかを確かめる */
    private void requireRunnable(JarInfo info, Release release) throws IOException {
        if (info == null || !info.minecraftVersion().equals(release.minecraftVersion())) {
            throw new WorldTaskException(WorldErrorCode.INVALID_SERVER_JAR, "Minecraft の本体として読み込めません");
        }
        if (info.javaVersion() > Runtime.version().feature()) {
            throw new WorldTaskException(WorldErrorCode.JAVA_UNSUPPORTED, "このサーバーの Java では動きません");
        }
        WorldVersion world = worldVersion();
        if (world != null && info.worldVersion() < world.dataVersion()) {
            throw new WorldTaskException(WorldErrorCode.DOWNGRADE_NOT_ALLOWED, "ワールドより古いバージョンです");
        }
    }

    private boolean isStopped() {
        return server.getDetailedStatus().equals("OFFLINE") && !server.isServerRunning();
    }

    private void requireStopped() {
        if (!isStopped()) {
            throw new WorldTaskException(WorldErrorCode.SERVER_NOT_STOPPED, "サーバーの停止中のみ切り替えられます");
        }
    }

    /**
     * ワールドがまだ無ければ null
     *
     * @throws IOException level.dat を読めない。版を確かめずに切り替えないよう、止める
     */
    WorldVersion worldVersion() throws IOException {
        Path world = worldLocator.worldDir();
        if (!Files.isRegularFile(world.resolve("level.dat"))) return null;
        return WorldVersion.of(WorldSnapshot.levelData(world));
    }

    private static WorldTaskException invalidState() {
        return new WorldTaskException(WorldErrorCode.INVALID_STATE, "今は実行できません");
    }
}
