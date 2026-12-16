package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.ExportOverview.Dimension;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorldExportServiceTest {
    @TempDir
    Path temp;

    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private final WorldTaskRunner runner = new WorldTaskRunner(server, mock(ApplicationEventPublisher.class));
    private WorldExportService service;

    @BeforeEach
    void setUp() throws IOException {
        for (String file : List.of(
                "level.dat", "level.dat_old", "session.lock", "data/minecraft/weather.dat",
                "players/data/a.dat", "playerdata/a.dat", "datapacks/a.zip",
                "dimensions/minecraft/overworld/region/r.0.0.mca", "dimensions/minecraft/overworld/data/x.dat",
                "dimensions/minecraft/the_nether/region/r.0.0.mca", "dimensions/pack/sky/high/region/r.0.0.mca")) {
            Path path = temp.resolve("data/world").resolve(file);
            Files.createDirectories(path.getParent());
            Files.writeString(path, "1234");
        }
        service = new WorldExportService(
                runner, new WorldLocator(temp.resolve("data").toString()), temp.resolve("backups").toString());
        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("ONLINE");
    }

    @Test
    void listsDimensions() throws IOException {
        assertEquals(List.of(
                new Dimension("minecraft:overworld", 8),
                new Dimension("minecraft:the_nether", 4),
                new Dimension("pack:sky/high", 4)), service.dimensions());
    }

    @Test
    void exportsOnlySelectedDimensions() throws Exception {
        UUID id = export(Set.of("minecraft:overworld", "pack:sky/high"));

        assertNull(runner.getLastResult().error());
        try (ZipFile zip = new ZipFile(service.getFile(id).toFile())) {
            assertEquals(Set.of(
                    "world/level.dat", "world/data/minecraft/weather.dat",
                    "world/dimensions/minecraft/overworld/region/r.0.0.mca",
                    "world/dimensions/minecraft/overworld/data/x.dat",
                    "world/dimensions/pack/sky/high/region/r.0.0.mca"
            ), zip.stream().map(ZipEntry::getName).collect(Collectors.toSet()));
        }
        InOrder order = inOrder(server);
        order.verify(server).pauseSaving();
        order.verify(server).resumeSaving();
    }

    @Test
    void rejectsUnknownDimensions() {
        for (Set<String> selected : List.of(Set.<String>of(), Set.of("minecraft:../../players"))) {
            WorldTaskException error = assertThrows(WorldTaskException.class, () -> service.start(selected));
            assertEquals(WorldErrorCode.INVALID_STATE, error.getCode());
        }
    }

    @Test
    void deletesOldExports() throws Exception {
        UUID old = export(Set.of("minecraft:overworld"));
        UUID recent = export(Set.of("minecraft:overworld"));
        Files.setLastModifiedTime(service.getFile(old), FileTime.from(Instant.now().minus(Duration.ofHours(2))));

        service.deleteOld();
        assertThrows(NoSuchFileException.class, () -> service.getFile(old));
        assertTrue(Files.exists(service.getFile(recent)));
    }

    private UUID export(Set<String> dimensions) throws Exception {
        UUID id = service.start(dimensions);
        long limit = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (runner.getOperation() != WorldOperation.NONE) {
            assertTrue(System.nanoTime() < limit, "処理が終わりません");
            Thread.sleep(5);
        }
        return id;
    }
}
