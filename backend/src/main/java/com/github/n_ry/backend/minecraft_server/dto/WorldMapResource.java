package com.github.n_ry.backend.minecraft_server.dto;

import java.io.InputStream;
import java.util.Map;

/** BlueMap から受け取った応答。body は受け取った側で閉じる */
public record WorldMapResource(int status, Map<String, String> headers, InputStream body) {
}
