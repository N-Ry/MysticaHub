package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.LeafClient.Release;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 実際の GitHub にはつながず、応答の読み取りと、接続する前の確認だけを確かめる */
class LeafClientTest {
    private static final String PREFIX = "/Winds-Studio/Leaf/releases/download/";

    @TempDir
    Path temp;

    private final LeafClient client = new LeafClient("http://127.0.0.1:9", PREFIX, "test",
            JsonMapper.builder().build(), Clock.systemUTC());

    @Test
    void readsOnlyStableReleasesWithHashes() {
        String sha = "c".repeat(64);
        String json = """
                [
                  {"tag_name": "ver-1.21.11", "draft": false, "prerelease": false, "published_at": "2026-12-21T00:00:00Z",
                   "assets": [{"name": "leaf-1.21.11-187.jar", "size": 10, "digest": "sha256:%1$s",
                               "browser_download_url": "https://github.com/x.jar"}]},
                  {"tag_name": "ver-26.3", "draft": false, "prerelease": false, "published_at": "2026-12-22T00:00:00Z",
                   "assets": [{"name": "leaf-26.3-41.jar", "size": 20, "digest": "sha256:%1$s",
                               "browser_download_url": "https://github.com/y.jar"}], "body": "ignored"},
                  {"tag_name": "ver-26.4", "draft": false, "prerelease": true, "published_at": "2026-12-22T00:00:00Z",
                   "assets": [{"name": "leaf-26.4-1.jar", "size": 20, "digest": "sha256:%1$s"}]},
                  {"tag_name": "ver-26.2", "draft": false, "prerelease": false, "published_at": "2026-12-20T00:00:00Z",
                   "assets": [{"name": "leaf-26.2-138.jar", "size": 20, "digest": null}]},
                  {"tag_name": "ver-26.1", "draft": false, "prerelease": false, "published_at": "2026-12-20T00:00:00Z",
                   "assets": [{"name": "leaf-26.0-1.jar", "size": 20, "digest": "sha256:%1$s"}]},
                  {"tag_name": "nightly", "draft": false, "prerelease": false, "assets": []}
                ]
                """.formatted(sha);

        List<Release> releases = client.parse(json.getBytes(StandardCharsets.UTF_8));

        // 26.x は 1.21.x より新しい。ハッシュが無いもの、名前が合わないもの、プレリリースは除く
        assertEquals(List.of("26.3", "1.21.11"), releases.stream().map(Release::minecraftVersion).toList());
        Release latest = releases.getFirst();
        assertEquals(41, latest.build());
        assertEquals(sha, latest.sha256());
        assertEquals(Instant.parse("2026-12-22T00:00:00Z"), latest.publishedAt());
        assertCode(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, () -> client.parse("{}".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void downloadsOnlyFromTheLeafReleasesOnGitHub() {
        for (String url : List.of(
                "http://github.com" + PREFIX + "ver-26.3/leaf-26.3-41.jar",
                "https://example.com" + PREFIX + "ver-26.3/leaf-26.3-41.jar",
                "https://github.com/someone/else/releases/download/v1/leaf.jar",
                "https://user@github.com" + PREFIX + "a.jar",
                "not a url")) {
            Release release = new Release("26.3", 41, "leaf-26.3-41.jar", 10, "c".repeat(64), url, Instant.EPOCH);
            assertCode(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, () -> client.download(release, temp.resolve("a"), 100));
        }
        Release large = new Release("26.3", 41, "leaf-26.3-41.jar", 101, "c".repeat(64),
                "https://github.com" + PREFIX + "a.jar", Instant.EPOCH);
        assertCode(WorldErrorCode.TOO_LARGE, () -> client.download(large, temp.resolve("a"), 100));

        // 転送先は、GitHub のファイルの配布用のホストだけ
        Set<String> hosts = Set.of("release-assets.githubusercontent.com");
        assertNotNull(LeafClient.requireHost("https://release-assets.githubusercontent.com/a?token=x", hosts));
        assertCode(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, () -> LeafClient.requireHost("https://evil.example/a", hosts));
        assertCode(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, () -> LeafClient.requireHost(null, hosts));
    }

    @Test
    void comparesMinecraftVersionsNumerically() {
        assertTrue(LeafClient.compareVersions("26.1", "1.21.11") > 0);
        assertTrue(LeafClient.compareVersions("1.21.11", "1.21.9") > 0);
        assertTrue(LeafClient.compareVersions("26.1.2", "26.1") > 0);
        assertEquals(0, LeafClient.compareVersions("26.1.0", "26.1"));
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }
}
