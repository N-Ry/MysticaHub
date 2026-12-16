package com.github.n_ry.backend.api.discord;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Service
public class DiscordService {
    @Value("${discord.token}")
    private String token;

    @Value("${discord.channel-id}")
    private String channelId;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DiscordUploadResponse upload(MultipartFile file) throws IOException {
        return upload(file.getOriginalFilename(), file.getBytes());
    }

    public DiscordUploadResponse upload(String fileName, byte[] content) throws IOException {
        String url = String.format(
                "https://discord.com/api/v10/channels/%s/messages",
                channelId
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Authorization", "Bot " + token);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() { return fileName; }
        });

        HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(url, requestEntity, String.class);

        JsonNode root = objectMapper.readTree(response.getBody());

        String messageId = root.path("id").asText();
        JsonNode attachment = root.path("attachments").get(0);
        String discordUrl = attachment.path("url").asText();

        return new DiscordUploadResponse(
                discordUrl,
                messageId
        );
    }

    /**
     * Discord の添付ファイル URL は有効期限付きのため、メッセージから最新の URL を取得する。
     * 取得できない場合は保存済みの URL を返す。
     */
    public String resolveAttachmentUrl(FileMetadata metadata) {
        String url = String.format(
                "https://discord.com/api/v10/channels/%s/messages/%s",
                channelId,
                metadata.getMessageId()
        );

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bot " + token);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    String.class
            );

            String latestUrl = objectMapper.readTree(response.getBody())
                    .path("attachments").path(0).path("url").asText();

            return latestUrl.isEmpty() ? metadata.getUrl() : latestUrl;
        } catch (Exception e) {
            System.out.println("Failed to refresh attachment URL: " + e.getMessage());
            return metadata.getUrl();
        }
    }

    public void delete(FileMetadata metadata) {
        String url = String.format(
                "https://discord.com/api/v10/channels/%s/messages/%s",
                channelId,
                metadata.getMessageId()
        );

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bot " + token);
        HttpEntity<Void> requestEntity = new HttpEntity<>(headers);

        try {
            // リクエストを送信
            restTemplate.exchange(
                    url,
                    HttpMethod.DELETE,
                    requestEntity,
                    Void.class
            );

        } catch (HttpClientErrorException.NotFound e) {
            // メッセージがDiscord側で既に削除されていた場合は無視してDB削除に進む
            System.out.println(
                    "Message already deleted on Discord server."
            );
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to delete file from Discord: " + e.getMessage()
            );
        }
    }
}
