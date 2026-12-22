package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.DiskUsage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DiskUsageServiceTest {
    @TempDir
    Path temp;

    private DiskUsageService service() {
        return new DiskUsageService(new WorldLocator(temp.resolve("data").toString()),
                temp.resolve("servers").toString(), temp.resolve("backups").toString(), temp.resolve("changes").toString());
    }

    private void write(String path, int bytes) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[bytes]);
    }

    @Test
    void sumsEachFolderAfterRefresh() throws IOException {
        write("data/world/region/r.0.0.mca", 300);
        write("data/plugins/a.jar", 50);
        write("servers/leaf.jar", 100);
        write("backups/a.zip", 70);
        write("changes/1/x.dat", 9);
        DiskUsageService service = service();

        assertNull(service.usage().breakdown());
        service.refresh();

        DiskUsage.Breakdown breakdown = service.usage().breakdown();
        assertEquals(450, breakdown.server());
        assertEquals(70, breakdown.backups());
        assertEquals(9, breakdown.changes());
        assertNotNull(breakdown.measuredAt());
    }

    @Test
    void missingFoldersCountAsEmpty() throws IOException {
        DiskUsageService service = service();
        service.refresh();

        DiskUsage usage = service.usage();
        assertTrue(usage.total() > 0);
        assertTrue(usage.used() >= 0 && usage.used() <= usage.total());
        assertEquals(0, usage.breakdown().server() + usage.breakdown().backups() + usage.breakdown().changes());
    }
}
