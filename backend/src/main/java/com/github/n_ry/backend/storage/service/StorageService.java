package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.api.discord.DiscordUploadResponse;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.dto.FileMetadataDto;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.repository.FileSpecification;
import com.github.n_ry.backend.user.SecurityUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
public class StorageService {
    private final DiscordService discordService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final FileMetadataRepository fileRepository;
    private final ProjectRepository projectRepository;

    public StorageService(
            DiscordService discordService,
            FileMetadataRepository fileRepository,
            ProjectRepository projectRepository
    ) {
        this.discordService = discordService;
        this.fileRepository = fileRepository;
        this.projectRepository = projectRepository;
    }

    public FileMetadata upload(
            MultipartFile file,
            FileMetadataDto metadata,
            SecurityUser currentUser
    ) throws IOException {
        DiscordUploadResponse response = discordService.upload(file);

        Project project = null;

        FileMetadata fileMetadata =  FileMetadata.builder()
                .name(metadata.name())
                .url(response.url())
                .messageId(response.messageId())
                .user(currentUser.getUser())
                .project(project)
                .mimeType(file.getContentType())
                .size(file.getSize())
                .isPublic(metadata.isPublic())
                .version(metadata.version())
                .tags(metadata.getTagList())
                .comment(metadata.comment())
                .build();

        return fileRepository.save(fileMetadata);
    }

    public Page<FileMetadata> findAll(String sortBy, String sortOrder, int page, int size) {
        Sort.Direction direction = Sort.Direction.fromString(sortOrder);
        Sort sort = Sort.by(direction, sortBy);

        Pageable pageable = PageRequest.of(page, size, sort);

        return fileRepository.findAll(pageable);
    }

    public Page<FileMetadata> searchFiles(
            String sortBy,
            String sortOrder,
            String query,
            FileFilterDto filter,
            int page,
            int size
    ) {
        Sort.Direction direction = Sort.Direction.fromString(sortOrder);
        Sort sort = Sort.by(direction, sortBy);

        FileSpecification specification = new FileSpecification();

        return fileRepository.findAll(
                specification.withConditions(query, filter),
                PageRequest.of(page, size, sort)
        );
    }

    public byte[] download(Long fileId) {
        FileMetadata metadata = fileRepository.findById(fileId)
                .orElseThrow(
                        () -> new RuntimeException("File not found")
                );

        return restTemplate.getForObject(
                metadata.getUrl(),
                byte[].class
        );
    }

    public void delete(Long fileId) {
        FileMetadata metadata = fileRepository.findById(fileId)
                .orElseThrow(
                        () -> new RuntimeException("File not found")
                );

        discordService.delete(metadata);
        fileRepository.delete(metadata);
    }

    public List<String> getFileNameSuggestions(String prefix) {
        // 最大50件に制限して取得する
        return fileRepository.findDistinctNamesByPrefix(prefix, PageRequest.of(0, 50));
    }
}
