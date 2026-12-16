package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldMapResource;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class WorldMapServiceTest {
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer blueMap;
    private WorldMapService service;

    @BeforeEach
    void setUp() throws IOException {
        blueMap = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        blueMap.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getRawPath();
            requests.add(path + " " + exchange.getRequestHeaders().getFirst("Accept-Encoding"));
            exchange.getResponseHeaders().set("Content-Encoding", "gzip");
            exchange.getResponseHeaders().set("Set-Cookie", "a=b");
            byte[] body = "tile".getBytes();
            switch (path) {
                case "/unrendered" -> exchange.sendResponseHeaders(204, -1);
                case "/broken" -> exchange.sendResponseHeaders(500, -1);
                default -> {
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            }
            exchange.close();
        });
        blueMap.start();
        service = new WorldMapService("http://127.0.0.1:" + blueMap.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        blueMap.stop(0);
    }

    @Test
    void relaysTilesWithoutDecompressing() throws Exception {
        WorldMapResource tile = service.fetch("/maps/world/tiles/0/x1/z-2.prbm", Map.of("Accept-Encoding", "gzip"));

        assertEquals(200, tile.status());
        assertEquals("tile", new String(tile.body().readAllBytes()));
        assertEquals("gzip", tile.headers().get("Content-Encoding"));
        assertFalse(tile.headers().containsKey("Set-Cookie"));
        assertEquals(List.of("/maps/world/tiles/0/x1/z-2.prbm gzip"), requests);
    }

    @Test
    void keepsNoContentForUnrenderedTilesAndHidesServerErrors() throws Exception {
        assertEquals(204, service.fetch("/unrendered", Map.of()).status());
        assertEquals(502, service.fetch("/broken", Map.of()).status());
        assertEquals(404, service.fetch("/%zz", Map.of()).status());
    }

    @Test
    void doesNotRelayEventStreams() throws Exception {
        assertEquals(204, service.fetch("/maps/world/live/sse", Map.of()).status());
        assertTrue(requests.isEmpty());
    }

    @Test
    void failsWhenBlueMapIsNotRunning() {
        blueMap.stop(0);
        assertThrows(IOException.class, () -> service.fetch("/settings.json", Map.of()));
    }
}
