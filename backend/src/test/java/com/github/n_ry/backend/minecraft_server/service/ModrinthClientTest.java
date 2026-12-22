package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.Version;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.VersionFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 実際の Modrinth にはつながず、接続する前の確認と応答の読み取りだけを確かめる */
class ModrinthClientTest {
    private static final String SHA512 = "a".repeat(128);

    @TempDir
    Path temp;

    // 接続先は使われない（どれも接続する前に断る）
    private final ModrinthClient client = new ModrinthClient("http://127.0.0.1:9", "test", JsonMapper.builder().build());

    @Test
    void readsVersionsAndIgnoresUnknownFields() {
        String json = """
                {"id": "v1", "project_id": "p1", "version_number": "1.0", "version_type": "release",
                 "loaders": ["paper"], "game_versions": ["26.4"], "unknown": {"x": 1},
                 "files": [{"url": "https://cdn.modrinth.com/a.jar", "filename": "a.jar", "primary": true,
                            "size": 10, "hashes": {"sha512": "x", "sha1": "y"}, "file_type": null}],
                 "dependencies": [{"project_id": "p2", "version_id": null, "dependency_type": "required"}]}
                """;

        Version version = client.parse(json.getBytes(StandardCharsets.UTF_8), new TypeReference<>() {});

        assertEquals("p1", version.projectId());
        assertEquals(List.of("26.4"), version.gameVersions());
        assertEquals("a.jar", version.files().getFirst().filename());
        assertEquals("required", version.dependencies().getFirst().dependencyType());
        assertCode(WorldErrorCode.CATALOG_UNAVAILABLE,
                () -> client.parse("<html>".getBytes(StandardCharsets.UTF_8), new TypeReference<Version>() {}));
    }

    @Test
    void downloadsOnlyFromModrinthOverHttps() {
        for (String url : List.of(
                "http://cdn.modrinth.com/a.jar",
                "https://example.com/a.jar",
                "https://cdn.modrinth.com.example.com/a.jar",
                "https://user@cdn.modrinth.com/a.jar",
                "https://cdn.modrinth.com:8443/a.jar",
                "file:///etc/passwd",
                "not a url")) {
            assertCode(WorldErrorCode.CATALOG_UNAVAILABLE, () -> download(url, SHA512, 10));
        }
        assertCode(WorldErrorCode.DOWNLOAD_MISMATCH, () -> download("https://cdn.modrinth.com/a.jar", null, 10));
        assertCode(WorldErrorCode.DOWNLOAD_MISMATCH, () -> download("https://cdn.modrinth.com/a.jar", "zz", 10));
        assertCode(WorldErrorCode.TOO_LARGE, () -> download("https://cdn.modrinth.com/a.jar", SHA512, 101));
        assertFalse(Files.exists(temp.resolve("a.jar")));
    }

    @Test
    void rejectsIdsThatAreNotModrinthIds() {
        for (String id : List.of("../search", "a/b", "a?b", "", "a b")) {
            assertCode(WorldErrorCode.NO_COMPATIBLE_VERSION, () -> ModrinthClient.id(id));
        }
        assertEquals("AbC123", ModrinthClient.id("AbC123"));
    }

    private void download(String url, String sha512, long size) throws Exception {
        Map<String, String> hashes = sha512 == null ? Map.of() : Map.of("sha512", sha512);
        client.download(new VersionFile(url, "a.jar", true, size, hashes), temp.resolve("a.jar"), 100);
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }
}
