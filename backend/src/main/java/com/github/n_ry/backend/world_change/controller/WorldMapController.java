package com.github.n_ry.backend.world_change.controller;

import com.github.n_ry.backend.world_change.dto.WorldMap;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.service.WorldMapService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Duration;

@RestController
@RequestMapping("/api/server/map")
public class WorldMapController {
    private final WorldMapService mapService;

    public WorldMapController(WorldMapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping("/{dimension}")
    public WorldMap getMap(@PathVariable Dimension dimension) throws IOException {
        return mapService.getMap(dimension);
    }

    // 地形が変わると URL の version も変わるため、ブラウザに残してよい
    @GetMapping("/{dimension}/tile")
    public ResponseEntity<Resource> getTile(
            @PathVariable Dimension dimension, @RequestParam int x, @RequestParam int z
    ) throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(new FileSystemResource(mapService.getTile(dimension, x, z)));
    }
}
