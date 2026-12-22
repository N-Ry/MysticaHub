package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.api.discord.DiscordUploadResponse;
import com.github.n_ry.backend.auth.model.SecurityUser;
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
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StorageServiceTest {
    private static final FileUpdateRequest VALID =
            new FileUpdateRequest(" new.png ", List.of("a", " a ", "", "b"), 2003, false, "memo");

    private static final MockMultipartFile UPLOAD = new MockMultipartFile("file", new byte[]{1});

    private final FileMetadataRepository repository = mock(FileMetadataRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final DiscordService discordService = mock(DiscordService.class);
    private final StorageService service = new StorageService(discordService, repository, projects, members);
    private FileMetadata file;

    @BeforeEach
    void setUp() {
        file = FileMetadata.builder().name("old.png").user(user(1L, "GUEST").getUser()).version(1000).isPublic(true)
                .seriesId(10L).tags(List.of("castle")).build();
        file.setId(10L);
        when(repository.findById(10L)).thenReturn(Optional.of(file));
        when(repository.findSeries(10L)).thenAnswer(invocation -> List.of(file));
        when(repository.save(any())).thenAnswer(invocation -> {
            FileMetadata saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(77L);
            }
            return saved;
        });
    }

    @Test
    void uploadKeepsSelectedProject() throws Exception {
        when(projects.findById(5L)).thenReturn(Optional.of(new Project("castle", null)));
        when(discordService.upload(any())).thenReturn(new DiscordUploadResponse("url", "1"));

        assertEquals("castle", service.upload(UPLOAD, metadata(5L), user(1L, "GUEST")).getProject().getName());
        assertEquals(77L, service.upload(UPLOAD, metadata(null), user(1L, "GUEST")).getSeriesId());
        assertNull(service.upload(UPLOAD, metadata(null), user(1L, "GUEST")).getProject());
    }

    @Test
    void uploadToMissingProjectSendsNothing() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.upload(UPLOAD, metadata(99L), user(1L, "GUEST")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(discordService);
    }

    @Test
    void generatedFileIsPublicAndBelongsToProject() throws Exception {
        when(discordService.upload(any(), any())).thenReturn(new DiscordUploadResponse("url", "1"));
        FileMetadata saved = service.saveGenerated(
                "list.txt", "text/plain", new byte[]{1, 2}, 1001, 10L, new Project("castle", null), user(1L, "GUEST"));

        verify(discordService).upload("list.txt", new byte[]{1, 2});
        assertEquals("castle", saved.getProject().getName());
        assertEquals(1001, saved.getVersion());
        assertEquals(2, saved.getSize());
        assertTrue(saved.getIsPublic());
        assertEquals(10L, saved.getSeriesId());
    }

    // ===== 新しい版の投稿 =====

    private static final FileVersionRequest NEXT = new FileVersionRequest(" new.png ", 1001, "fix");

    @Test
    void projectMemberAddsVersionWithLatestSettings() throws Exception {
        Project project = putInProject(9L, 2L);
        when(discordService.upload(any())).thenReturn(new DiscordUploadResponse("url", "1"));

        FileMetadata saved = service.addVersion(10L, UPLOAD, NEXT, user(2L, "GUEST"));

        assertEquals("new.png", saved.getName());
        assertEquals(1001, saved.getVersion());
        assertEquals(10L, saved.getSeriesId());
        assertSame(project, saved.getProject());
        assertEquals(List.of("castle"), saved.getTags());
        assertTrue(saved.getIsPublic());
        assertEquals("fix", saved.getComment());
        assertEquals(2L, saved.getUser().getId());
    }

    @Test
    void uploaderProjectOwnerAndAdminCanAddVersion() throws Exception {
        putInProject(9L, 2L);
        when(discordService.upload(any())).thenReturn(new DiscordUploadResponse("url", "1"));

        for (SecurityUser allowed : List.of(user(1L, "GUEST"), user(9L, "GUEST"), user(3L, "ADMIN"))) {
            assertEquals(10L, service.addVersion(10L, UPLOAD, NEXT, allowed).getSeriesId());
        }
    }

    @Test
    void outsidersCannotAddVersion() {
        putInProject(9L, 2L);

        for (SecurityUser denied : List.of(user(3L, "GUEST"), user(3L, "MODERATOR"))) {
            assertAddStatus(HttpStatus.FORBIDDEN, NEXT, denied);
        }
        // プロジェクトに入っていないファイルは、アップロードした本人と管理者だけ
        file.setProject(null);
        assertAddStatus(HttpStatus.FORBIDDEN, NEXT, user(2L, "GUEST"));
        verifyNoInteractions(discordService);
        verify(repository, never()).save(any());
    }

    @Test
    void privateFileOfOthersIsNotFoundWhenAddingVersion() {
        putInProject(9L, 2L);
        file.setIsPublic(false);

        assertAddStatus(HttpStatus.NOT_FOUND, NEXT, user(2L, "GUEST"));
        verifyNoInteractions(discordService);
    }

    @Test
    void newVersionMustBeNewerThanAllVersions() {
        FileMetadata hidden = FileMetadata.builder().name("old.png").user(user(9L, "GUEST").getUser())
                .version(2000).isPublic(false).seriesId(10L).build();
        when(repository.findSeries(10L)).thenReturn(List.of(hidden, file));
        SecurityUser uploader = user(1L, "GUEST");

        assertAddStatus(HttpStatus.CONFLICT, new FileVersionRequest("a", 1000, null), uploader);
        assertAddStatus(HttpStatus.CONFLICT, new FileVersionRequest("a", 1500, null), uploader);
        verifyNoInteractions(discordService);
    }

    @Test
    void invalidVersionRequestIsRejected() {
        SecurityUser uploader = user(1L, "GUEST");

        assertAddStatus(HttpStatus.BAD_REQUEST, new FileVersionRequest(" ", 1001, null), uploader);
        assertAddStatus(HttpStatus.BAD_REQUEST, new FileVersionRequest("a", null, null), uploader);
        assertAddStatus(HttpStatus.BAD_REQUEST, new FileVersionRequest("a", 1_000_000, null), uploader);
        assertAddStatus(HttpStatus.BAD_REQUEST, new FileVersionRequest("a", 1001, "x".repeat(256)), uploader);
        verifyNoInteractions(discordService);
    }

    @Test
    void versionListHidesPrivateVersionsOfOthers() {
        FileMetadata hidden = FileMetadata.builder().name("old.png").user(user(9L, "GUEST").getUser())
                .version(2000).isPublic(false).seriesId(10L).build();
        when(repository.findSeries(10L)).thenReturn(List.of(hidden, file));

        FileVersionsResponse forOther = service.findVersions(10L, user(2L, "GUEST"));
        assertEquals(List.of(1000), forOther.versions().stream().map(FileResponse::version).toList());
        assertFalse(forOther.canAddVersion());

        assertTrue(service.findVersions(10L, user(1L, "GUEST")).canAddVersion());
        assertEquals(2, service.findVersions(10L, user(3L, "ADMIN")).versions().size());
    }

    // ===== 新しい版の候補 =====

    @Test
    void candidatesAreFilesThatCanTakeAVersion() {
        // file（old.png、本人のもの）と、名前が似ているが投稿できない他人のファイル、拡張子が違うファイル
        FileMetadata others = version(20L, 1000, true, 9L);
        others.setSeriesId(20L);
        FileMetadata otherType = version(30L, 1000, true, 1L);
        otherType.setName("old.txt");
        otherType.setSeriesId(30L);
        when(repository.findVisibleByNamePrefix(eq("old"), eq(1L), eq(false), any()))
                .thenReturn(List.of(otherType, others, file));
        when(repository.findSeries(20L)).thenReturn(List.of(others));

        List<FileResponse> candidates = service.findVersionCandidates("old_v2.png", null, user(1L, "GUEST"));

        assertEquals(List.of(10L), candidates.stream().map(FileResponse::id).toList());
    }

    @Test
    void candidateIsTheLatestVersionEvenIfRenamed() {
        FileMetadata renamed = version(11L, 1001, true, 1L);
        renamed.setName("new-name.png");
        when(repository.findVisibleByNamePrefix(eq("old"), eq(1L), eq(false), any())).thenReturn(List.of(file));
        when(repository.findSeries(10L)).thenReturn(List.of(renamed, file));

        assertEquals(1001, service.findVersionCandidates("old.png", null, user(1L, "GUEST")).getFirst().version());
    }

    @Test
    void candidatesInTheSameProjectComeFirst() {
        putInProject(9L, 2L);
        FileMetadata elsewhere = version(20L, 1000, true, 2L);
        elsewhere.setSeriesId(20L);
        when(repository.findVisibleByNamePrefix(eq("old"), eq(2L), eq(false), any())).thenReturn(List.of(elsewhere, file));
        when(repository.findSeries(20L)).thenReturn(List.of(elsewhere));

        assertEquals(List.of(10L, 20L), service.findVersionCandidates("old.png", 5L, user(2L, "GUEST"))
                .stream().map(FileResponse::id).toList());
        assertTrue(service.findVersionCandidates(" ", 5L, user(2L, "GUEST")).isEmpty());
    }

    // ===== 一覧 =====

    @Test
    void groupedListCountsVisiblePastVersions() {
        FileMetadata older = version(5L, 900, true, 1L);
        FileMetadata hidden = version(6L, 950, false, 9L);
        FileMetadata sameNumberButOlder = version(7L, 1000, true, 1L);
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(file)));
        when(repository.findBySeriesIdIn(List.of(10L))).thenReturn(List.of(file, older, hidden, sameNumberButOlder));

        assertEquals(2, search("LATEST", user(2L, "GUEST")).pastVersionCount());
        assertEquals(3, search("LATEST", user(3L, "ADMIN")).pastVersionCount());
        assertNull(search(null, user(2L, "GUEST")).pastVersionCount());
    }

    private FileResponse search(String version, SecurityUser user) {
        return service.searchFiles("id", "DESC", "", new FileFilterDto(null, null, version, null), 0, 10, user)
                .getContent().getFirst();
    }

    private static FileMetadata version(Long id, int version, boolean isPublic, Long uploaderId) {
        FileMetadata file = FileMetadata.builder().name("old.png").user(user(uploaderId, "GUEST").getUser())
                .version(version).isPublic(isPublic).seriesId(10L).build();
        file.setId(id);
        return file;
    }

    /** ファイルを、立ち上げユーザーが ownerId で memberId が参加しているプロジェクトに入れる */
    private Project putInProject(Long ownerId, Long memberId) {
        Project project = new Project("castle", user(ownerId, "GUEST").getUser());
        project.setId(5L);
        file.setProject(project);
        when(projects.findById(5L)).thenReturn(Optional.of(project));
        when(members.findByProject(5L)).thenReturn(List.of(
                new ProjectMember(project, user(memberId, "GUEST").getUser(), ProjectMember.Role.MEMBER)));
        return project;
    }

    private void assertAddStatus(HttpStatus expected, FileVersionRequest request, SecurityUser user) {
        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class, () -> service.addVersion(10L, UPLOAD, request, user));
        assertEquals(expected, exception.getStatusCode());
    }

    private static FileMetadataDto metadata(Long projectId) {
        return new FileMetadataDto("a.png", projectId, "", 1000, true, "");
    }

    @Test
    void uploaderCanUpdate() {
        FileResponse response = service.update(10L, VALID, user(1L, "GUEST"));

        assertEquals("new.png", response.name());
        assertEquals(List.of("a", "b"), response.tags());
        assertEquals(2003, response.version());
        assertEquals(false, response.isPublic());
        assertEquals("memo", response.comment());
        assertTrue(response.editable());
    }

    @Test
    void adminCanUpdateOthersFile() {
        assertEquals("new.png", service.update(10L, VALID, user(2L, "ADMIN")).name());
    }

    @Test
    void otherUsersAreForbidden() {
        assertStatus(HttpStatus.FORBIDDEN, 10L, VALID, user(2L, "MODERATOR"));
        assertEquals("old.png", file.getName());
        verify(repository, never()).save(any());
    }

    @Test
    void invalidValuesAreRejected() {
        SecurityUser uploader = user(1L, "GUEST");

        assertStatus(HttpStatus.BAD_REQUEST, 10L, new FileUpdateRequest(" ", null, 1000, true, null), uploader);
        assertStatus(HttpStatus.BAD_REQUEST, 10L, new FileUpdateRequest("a", null, 999, true, null), uploader);
        assertStatus(HttpStatus.BAD_REQUEST, 10L, new FileUpdateRequest("a", null, 1000, null, null), uploader);
        assertStatus(HttpStatus.BAD_REQUEST, 10L, new FileUpdateRequest("a", null, 1000, true, "x".repeat(256)), uploader);
    }

    @Test
    void missingFileIsNotFound() {
        assertStatus(HttpStatus.NOT_FOUND, 99L, VALID, user(1L, "GUEST"));
    }

    @Test
    void uploaderAndAdminCanDelete() {
        service.delete(10L, user(1L, "GUEST"));
        service.delete(10L, user(2L, "ADMIN"));

        verify(discordService, times(2)).delete(file);
        verify(repository, times(2)).delete(file);
    }

    @Test
    void otherUsersCannotDelete() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.delete(10L, user(2L, "MODERATOR")));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(discordService);
        verify(repository, never()).delete(any(FileMetadata.class));
    }

    @Test
    void privateFileIsHiddenFromOthers() {
        file.setIsPublic(false);
        SecurityUser other = user(2L, "MODERATOR");

        assertTrue(service.findDetail(10L, other).isEmpty());
        assertStatus(HttpStatus.NOT_FOUND, 10L, VALID, other);
        for (Executable action : List.<Executable>of(
                () -> service.download(10L, other),
                () -> service.delete(10L, other)
        )) {
            assertEquals(HttpStatus.NOT_FOUND,
                    assertThrows(ResponseStatusException.class, action).getStatusCode());
        }
        verifyNoInteractions(discordService);
    }

    @Test
    void privateFileIsVisibleToUploaderAndAdmin() {
        file.setIsPublic(false);

        assertTrue(service.findDetail(10L, user(1L, "GUEST")).isPresent());
        assertTrue(service.findDetail(10L, user(2L, "ADMIN")).isPresent());
    }

    @Test
    void publicFileIsVisibleToEveryone() {
        assertFalse(service.findDetail(10L, user(2L, "GUEST")).orElseThrow().editable());
    }

    private void assertStatus(HttpStatus expected, Long id, FileUpdateRequest request, SecurityUser user) {
        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class, () -> service.update(id, request, user));
        assertEquals(expected, exception.getStatusCode());
    }

    private static SecurityUser user(Long id, String role) {
        User user = new User("u" + id + "@example.com", "hash", "u" + id, List.of(new Role(1L, role, role)));
        user.setId(id);
        return new SecurityUser(user);
    }
}
