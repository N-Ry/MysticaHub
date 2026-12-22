package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServerJarStoreTest {
    @TempDir
    Path temp;

    @Test
    void importsTheOldSingleJarOnce() throws IOException {
        Path legacy = Files.write(temp.resolve("server.jar"), ServerVersionServiceTest.serverJar("26.1.2", 4790, 25));
        ServerJarStore store = store(legacy.toString());

        store.importLegacyJar();

        assertEquals("imported.jar", store.currentName());
        ServerJarStore.JarInfo info = store.info(store.current());
        assertEquals("26.1.2", info.minecraftVersion());
        assertEquals(4790, info.worldVersion());
        assertEquals(25, info.javaVersion());
        assertEquals(ServerJarStore.sha256(legacy), info.sha256());

        // 選び直した後に起動し直しても、取り込み直さない
        Files.write(store.dir().resolve("leaf-26.3-41.jar"), ServerVersionServiceTest.serverJar("26.3", 5023, 25));
        store.setCurrent("leaf-26.3-41.jar");
        store.importLegacyJar();
        assertEquals("leaf-26.3-41.jar", store.currentName());
    }

    @Test
    void choosesNothingWhenItCannotTellWhichJarWasUsed() throws IOException {
        ServerJarStore store = store("");
        Files.createDirectories(store.dir());
        Files.write(store.dir().resolve("a.jar"), new byte[1]);
        Files.write(store.dir().resolve("b.jar"), new byte[1]);

        store.importLegacyJar();

        assertNull(store.current());
        assertNull(store.info(store.dir().resolve("a.jar")));
    }

    @Test
    void refusesNamesOutsideTheFolder() throws IOException {
        ServerJarStore store = store("");
        for (String name : List.of("../a.jar", "a/b.jar", ".hidden.jar", "a.zip", "")) {
            assertEquals(WorldErrorCode.INVALID_SERVER_JAR,
                    assertThrows(WorldTaskException.class, () -> store.setCurrent(name)).getCode());
        }
        assertThrows(NoSuchFileException.class, () -> store.find("../server.jar"));
    }

    @Test
    void keepsSwitchHistoryAndSavedPlugins() throws IOException {
        ServerJarStore store = store("");
        Path plugin = Files.write(temp.resolve("Shop.jar"), new byte[]{1});

        String id = store.savePlugins(List.of(plugin));
        store.addSwitch(new ServerJarStore.Switch("a.jar", "b.jar", "backup.zip", id, Instant.EPOCH));

        assertEquals("a.jar", store.lastSwitch().from());
        assertTrue(store.hasSavedPlugins(id));
        assertEquals(List.of("Shop.jar"), store.savedPlugins(id).stream().map(p -> p.getFileName().toString()).toList());

        store.removeLastSwitch();
        assertNull(store.lastSwitch());
        assertFalse(store.hasSavedPlugins(id));
        assertFalse(store.hasSavedPlugins("../x"));
    }

    private ServerJarStore store(String legacy) {
        return new ServerJarStore(temp.resolve("servers").toString(), legacy, JsonMapper.builder().build());
    }
}
