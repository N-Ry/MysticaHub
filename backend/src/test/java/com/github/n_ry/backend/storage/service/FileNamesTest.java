package com.github.n_ry.backend.storage.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileNamesTest {
    @Test
    void versionAndCopySuffixesAreIgnored() {
        for (String name : new String[]{"Castle.png", "castle_v2.png", "castle-1.2.png", "castle ver.3.png", "castle (1).png"}) {
            assertEquals("castle", FileNames.baseName(name), name);
        }
    }

    @Test
    void nameOfOnlyDigitsKeepsItsDigits() {
        assertEquals("2024", FileNames.baseName("2024.txt"));
    }

    @Test
    void differentExtensionOrNameIsNotTheSameFile() {
        assertTrue(FileNames.looksLikeSameFile("map.glb", "Map_v3.GLB"));
        assertFalse(FileNames.looksLikeSameFile("map.glb", "map.gltf"));
        assertFalse(FileNames.looksLikeSameFile("map.glb", "map_city.glb"));
    }
}
