package com.github.n_ry.backend.minecraft_server.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** server.properties の level-name から、ワールドのフォルダを求める */
@Component
public class WorldLocator {
    private final Path dataDir;

    public WorldLocator(@Value("${minecraft.data.path}") String dataPath) {
        this.dataDir = Path.of(dataPath).toAbsolutePath().normalize();
    }

    public Path dataDir() {
        return dataDir;
    }

    public Path worldDir() throws IOException {
        Properties properties = new Properties();
        Path file = dataDir.resolve("server.properties");

        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                properties.load(reader);
            }
        }

        Path world = dataDir.resolve(properties.getProperty("level-name", "world")).normalize();
        if (world.equals(dataDir) || !world.startsWith(dataDir)) {
            throw new IOException("level-name の指定が不正です");
        }
        return world;
    }
}
