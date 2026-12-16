package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldMapResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minecraft サーバー内で動く BlueMap の Web サーバーから、地図のファイルを受け取る。
 * BlueMap には認証が無いため外部には公開せず、必ずここを通す
 */
@Service
public class WorldMapService {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(20);

    private static final Set<Integer> RELAYED_STATUSES = Set.of(200, 204, 304, 404);
    private static final List<String> RELAYED_HEADERS =
            List.of("Content-Type", "Content-Encoding", "Content-Length", "ETag", "Last-Modified");

    private final String baseUrl;
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public WorldMapService(@Value("${minecraft.map.url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * @param path    "/" で始まる、エンコード済みのパス
     * @param headers BlueMap に渡すヘッダー。Cookie などの認証情報は含めないこと
     * @throws IOException BlueMap に接続できない（サーバーの停止中や、プラグインが無いとき）
     */
    public WorldMapResource fetch(String path, Map<String, String> headers) throws IOException, InterruptedException {
        // 閲覧中ずっと接続を占有するため中継しない。地図側は、つながらなければ定期的な取得に切り替わる
        if (path.endsWith("/live/sse")) return empty(204);

        HttpRequest.Builder request;
        try {
            request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(RESPONSE_TIMEOUT);
        } catch (IllegalArgumentException e) {
            return empty(404);
        }
        headers.forEach(request::setHeader);

        HttpResponse<InputStream> response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        if (!RELAYED_STATUSES.contains(response.statusCode())) {
            response.body().close();
            return empty(502);
        }

        Map<String, String> relayed = new LinkedHashMap<>();
        for (String name : RELAYED_HEADERS) {
            response.headers().firstValue(name).ifPresent(value -> relayed.put(name, value));
        }
        return new WorldMapResource(response.statusCode(), relayed, response.body());
    }

    private static WorldMapResource empty(int status) {
        return new WorldMapResource(status, Map.of(), InputStream.nullInputStream());
    }
}
