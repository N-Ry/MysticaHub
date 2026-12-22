package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.api.discord.DiscordUploadResponse;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.dto.FileMetadataDto;
import com.github.n_ry.backend.storage.dto.FileResponse;
import com.github.n_ry.backend.storage.dto.FileUpdateRequest;
import com.github.n_ry.backend.storage.dto.FileVersionRequest;
import com.github.n_ry.backend.storage.dto.FileVersionsResponse;
import com.github.n_ry.backend.storage.dto.UploaderResponse;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.repository.FileSpecification;
import com.github.n_ry.backend.auth.model.SecurityUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class StorageService {
    private final DiscordService discordService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final FileMetadataRepository fileRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private static final int CANDIDATE_SEARCH_LIMIT = 200;
    private static final int MAX_CANDIDATES = 3;

    public StorageService(
            DiscordService discordService,
            FileMetadataRepository fileRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository memberRepository
    ) {
        this.discordService = discordService;
        this.fileRepository = fileRepository;
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
    }

    public FileMetadata upload(
            MultipartFile file,
            FileMetadataDto metadata,
            SecurityUser currentUser
    ) throws IOException {
        // 見つからない場合に Discord へファイルだけが残らないよう、送る前に確かめる
        Project project = metadata.projectId() == null ? null : projectRepository.findById(metadata.projectId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST));

        DiscordUploadResponse response = discordService.upload(file);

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

        return startSeries(fileRepository.save(fileMetadata));
    }

    /**
     * 新しくアップロードするファイルが、既存のファイルの新しい版かもしれないときの候補。
     * 拡張子が同じで、末尾の番号などを除いた名前が同じファイルのうち、新しい版を投稿できるものを、
     * 同じプロジェクトのものから順に返す。候補ごとに、閲覧できる中で最新の版を返す
     */
    @Transactional(readOnly = true)
    public List<FileResponse> findVersionCandidates(String name, Long projectId, SecurityUser currentUser) {
        if (name == null || name.isBlank()) {
            return List.of();
        }

        Map<Long, FileMetadata> matchBySeries = new LinkedHashMap<>();
        fileRepository.findVisibleByNamePrefix(
                        FileNames.baseName(name),
                        currentUser.getUser().getId(),
                        FileAccessPolicy.isAdmin(currentUser),
                        PageRequest.of(0, CANDIDATE_SEARCH_LIMIT)
                ).stream()
                .filter(file -> FileNames.looksLikeSameFile(name, file.getName()))
                .forEach(file -> matchBySeries.putIfAbsent(file.resolveSeriesId(), file));

        // 名前を変えた新しい版もあるため、最新の版は版のまとまりから選び直す
        return matchBySeries.values().stream()
                .map(file -> findVisibleSeries(file, currentUser).getFirst())
                .filter(file -> canAddVersion(file, file.getProject(), currentUser))
                .sorted(Comparator.comparing((FileMetadata file) -> !isInProject(file, projectId))
                        .thenComparing(PAST_FIRST.reversed()))
                .limit(MAX_CANDIDATES)
                .map(file -> FileResponse.from(file, currentUser))
                .toList();
    }

    private static boolean isInProject(FileMetadata file, Long projectId) {
        return projectId != null && file.getProject() != null && projectId.equals(file.getProject().getId());
    }

    /** 同じファイルの版を、新しい版から返す */
    @Transactional(readOnly = true)
    public FileVersionsResponse findVersions(Long fileId, SecurityUser currentUser) {
        List<FileMetadata> visible = findVisibleSeries(findVisible(fileId, currentUser), currentUser);

        return new FileVersionsResponse(
                canAddVersion(visible.getFirst(), visible.getFirst().getProject(), currentUser),
                visible.stream().map(file -> FileResponse.from(file, currentUser)).toList()
        );
    }

    /**
     * 既存のファイルの新しい版を投稿する。プロジェクト・タグ・公開設定は、閲覧できる中で最新の版から引き継ぐ。
     * 権限と番号を確かめてから Discord に送り、送ったあとで失敗してファイルだけが残らないようにする
     */
    public FileMetadata addVersion(
            Long fileId, MultipartFile file, FileVersionRequest request, SecurityUser currentUser
    ) throws IOException {
        FileMetadata target = findVisible(fileId, currentUser);
        Long seriesId = target.resolveSeriesId();
        List<FileMetadata> series = fileRepository.findSeries(seriesId);
        FileMetadata latest = series.stream()
                .filter(version -> FileAccessPolicy.canView(version, currentUser))
                .findFirst()
                .orElse(target);

        // 遅延読み込みのプロジェクトを、トランザクションの外でも使えるように読み直す
        Project project = latest.getProject() == null ? null
                : projectRepository.findById(latest.getProject().getId()).orElse(null);
        if (!canAddVersion(latest, project, currentUser)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!request.isValid()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        // 閲覧できない版も含めて、今ある版より大きい番号だけを受け付ける
        int currentMax = series.stream()
                .map(FileMetadata::getVersion)
                .filter(Objects::nonNull)
                .max(Integer::compare)
                .orElse(0);
        if (request.version() <= currentMax) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        DiscordUploadResponse response = discordService.upload(file);

        return fileRepository.save(FileMetadata.builder()
                .name(request.name().strip())
                .url(response.url())
                .messageId(response.messageId())
                .user(currentUser.getUser())
                .project(project)
                .mimeType(file.getContentType())
                .size(file.getSize())
                .isPublic(latest.getIsPublic())
                .version(request.version())
                .seriesId(seriesId)
                .tags(latest.getTags() == null ? List.of() : List.copyOf(latest.getTags()))
                .comment(request.comment())
                .build());
    }

    private List<FileMetadata> findVisibleSeries(FileMetadata target, SecurityUser currentUser) {
        List<FileMetadata> visible = fileRepository.findSeries(target.resolveSeriesId()).stream()
                .filter(version -> FileAccessPolicy.canView(version, currentUser))
                .toList();
        return visible.isEmpty() ? List.of(target) : visible;
    }

    private boolean canAddVersion(FileMetadata file, Project project, SecurityUser currentUser) {
        List<ProjectMember> members = project == null ? List.of() : memberRepository.findByProject(project.getId());
        return FileAccessPolicy.canAddVersion(file, project, members, currentUser);
    }

    /** 最初の版は、自分の ID を版のまとまりの ID にする（ID は保存するまで決まらない） */
    private FileMetadata startSeries(FileMetadata saved) {
        if (saved.getSeriesId() == null) {
            saved.setSeriesId(saved.getId());
            return fileRepository.save(saved);
        }
        return saved;
    }

    /** バックエンドで作ったファイルを、公開ファイルとして登録する。seriesId が null なら新しいファイルとする */
    public FileMetadata saveGenerated(
            String name, String mimeType, byte[] content, int version, Long seriesId, Project project,
            SecurityUser currentUser
    ) throws IOException {
        DiscordUploadResponse response = discordService.upload(name, content);

        return startSeries(fileRepository.save(FileMetadata.builder()
                .name(name)
                .url(response.url())
                .messageId(response.messageId())
                .user(currentUser.getUser())
                .project(project)
                .mimeType(mimeType)
                .size((long) content.length)
                .isPublic(true)
                .version(version)
                .seriesId(seriesId)
                .tags(List.of())
                .build()));
    }

    public Page<FileMetadata> findAll(String sortBy, String sortOrder, int page, int size) {
        Sort.Direction direction = Sort.Direction.fromString(sortOrder);
        Sort sort = Sort.by(direction, sortBy);

        Pageable pageable = PageRequest.of(page, size, sort);

        return fileRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Page<FileResponse> searchFiles(
            String sortBy,
            String sortOrder,
            String query,
            FileFilterDto filter,
            int page,
            int size,
            SecurityUser currentUser
    ) {
        Sort.Direction direction = Sort.Direction.fromString(sortOrder);
        Sort sort = Sort.by(direction, sortBy);

        FileSpecification specification = new FileSpecification();
        Page<FileMetadata> files = fileRepository.findAll(
                specification.withConditions(query, filter, currentUser),
                PageRequest.of(page, size, sort)
        );

        if (!FileSpecification.isLatestOnly(filter)) {
            return files.map(file -> FileResponse.from(file, currentUser));
        }
        Map<Long, List<FileMetadata>> seriesById = findVisibleSeries(files.getContent(), currentUser);
        return files.map(file -> FileResponse.from(
                file, currentUser, countPastVersions(file, seriesById.getOrDefault(file.getSeriesId(), List.of()))
        ));
    }

    /** ページに出す版のまとまりを、まとめて読み込む（1 行ごとに問い合わせないため） */
    private Map<Long, List<FileMetadata>> findVisibleSeries(List<FileMetadata> files, SecurityUser currentUser) {
        List<Long> seriesIds = files.stream().map(FileMetadata::getSeriesId).filter(Objects::nonNull).distinct().toList();
        if (seriesIds.isEmpty()) {
            return Map.of();
        }
        return fileRepository.findBySeriesIdIn(seriesIds).stream()
                .filter(file -> FileAccessPolicy.canView(file, currentUser))
                .collect(Collectors.groupingBy(FileMetadata::getSeriesId));
    }

    /** 一覧の行の版より前の版の数。並び順は版の一覧（findSeries）と同じく、番号、同じなら ID で決める */
    private static int countPastVersions(FileMetadata file, List<FileMetadata> series) {
        return (int) series.stream().filter(other -> PAST_FIRST.compare(other, file) < 0).count();
    }

    private static final Comparator<FileMetadata> PAST_FIRST = Comparator
            .comparing((FileMetadata file) -> file.getVersion() == null ? 0 : file.getVersion())
            .thenComparing(FileMetadata::getId);

    public List<UploaderResponse> findUploaders(SecurityUser currentUser) {
        return fileRepository.findUploaders(currentUser.getUser().getId(), FileAccessPolicy.isAdmin(currentUser))
                .stream()
                .map(UploaderResponse::from)
                .toList();
    }

    // user / project が遅延読み込みのため、トランザクション内で DTO に変換する
    @Transactional(readOnly = true)
    public Optional<FileResponse> findDetail(Long fileId, SecurityUser currentUser) {
        return fileRepository.findById(fileId)
                .filter(file -> FileAccessPolicy.canView(file, currentUser))
                .map(file -> FileResponse.from(file, currentUser));
    }

    @Transactional
    public FileResponse update(Long fileId, FileUpdateRequest request, SecurityUser currentUser) {
        FileMetadata file = findEditable(fileId, currentUser);

        if (!request.isValid()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        file.setName(request.name().strip());
        file.setTags(request.normalizedTags());
        file.setVersion(request.version());
        file.setIsPublic(request.isPublic());
        file.setComment(request.comment());

        return FileResponse.from(fileRepository.save(file), currentUser);
    }

    public byte[] download(Long fileId, SecurityUser currentUser) {
        FileMetadata metadata = findVisible(fileId, currentUser);

        return restTemplate.getForObject(
                URI.create(discordService.resolveAttachmentUrl(metadata)),
                byte[].class
        );
    }

    public void delete(Long fileId, SecurityUser currentUser) {
        FileMetadata metadata = findEditable(fileId, currentUser);

        discordService.delete(metadata);
        fileRepository.delete(metadata);
    }

    /** 閲覧できないファイルは、存在を知られないように 404 とする */
    private FileMetadata findVisible(Long fileId, SecurityUser currentUser) {
        return fileRepository.findById(fileId)
                .filter(file -> FileAccessPolicy.canView(file, currentUser))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private FileMetadata findEditable(Long fileId, SecurityUser currentUser) {
        FileMetadata file = findVisible(fileId, currentUser);

        if (!FileAccessPolicy.canEdit(file, currentUser)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        return file;
    }

    public List<String> getFileNameSuggestions(String prefix, SecurityUser currentUser) {
        // 最大50件に制限して取得する
        return fileRepository.findDistinctNamesByPrefix(
                prefix,
                currentUser.getUser().getId(),
                FileAccessPolicy.isAdmin(currentUser),
                PageRequest.of(0, 50)
        );
    }
}
