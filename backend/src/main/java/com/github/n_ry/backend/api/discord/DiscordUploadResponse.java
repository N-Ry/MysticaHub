package com.github.n_ry.backend.api.discord;

public record DiscordUploadResponse(
        String url,
        String messageId
) {
    public DiscordUploadResponse(String url, String messageId) {
        this.url = url;
        this.messageId = messageId;
    }
}
