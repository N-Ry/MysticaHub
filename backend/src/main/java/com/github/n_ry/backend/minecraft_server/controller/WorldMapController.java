package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.minecraft_server.dto.WorldMapResource;
import com.github.n_ry.backend.minecraft_server.service.WorldMapService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class WorldMapController {
    private static final String BASE_PATH = "/api/server/map";
    private static final List<String> FORWARDED_HEADERS =
            List.of("Accept-Encoding", "If-None-Match", "If-Modified-Since");

    private final WorldMapService mapService;

    public WorldMapController(WorldMapService mapService) {
        this.mapService = mapService;
    }

    // BlueMap の ETag は引用符が無く、ResponseEntity では書き換えられるため、応答に直接書き込む
    @GetMapping(BASE_PATH + "/**")
    public void getResource(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getRequestURI().substring(BASE_PATH.length());
        if (path.isEmpty()) {
            // 地図は相対パスでファイルを読むため、末尾の / が要る
            response.sendRedirect(BASE_PATH + "/");
            return;
        }

        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : FORWARDED_HEADERS) {
            String value = request.getHeader(name);
            if (value != null) headers.put(name, value);
        }

        WorldMapResource resource;
        try {
            resource = mapService.fetch(path, headers);
        } catch (IOException e) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }

        try (InputStream body = resource.body()) {
            response.setStatus(resource.status());
            resource.headers().forEach(response::setHeader);
            if (resource.status() == 200 || resource.status() == 304) {
                // ログインが必要な内容なので、共有キャッシュには残さない。ETag の無いタイルだけ短時間使い回す
                boolean canRevalidate = resource.status() == 304 || resource.headers().containsKey("ETag");
                response.setHeader("Cache-Control", canRevalidate ? "private, no-cache" : "private, max-age=300");
            }
            body.transferTo(response.getOutputStream());
        }
    }
}
