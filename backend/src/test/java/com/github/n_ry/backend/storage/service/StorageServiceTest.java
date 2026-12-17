package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.api.discord.DiscordUploadResponse;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.storage.dto.FileMetadataDto;
import com.github.n_ry.backend.storage.dto.FileResponse;
import com.github.n_ry.backend.storage.dto.FileUpdateRequest;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StorageServiceTest {
    private static final FileUpdateRequest VALID =
            new FileUpdateRequest(" new.png ", List.of("a", " a ", "", "b"), 2003, false, "memo");

    private static final MockMultipartFile UPLOAD = new MockMultipartFile("file", new byte[]{1});

    private final FileMetadataRepository repository = mock(FileMetadataRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final DiscordService discordService = mock(DiscordService.class);
    private final StorageService service = new StorageService(discordService, repository, projects);
    private FileMetadata file;

    @BeforeEach
    void setUp() {
        file = FileMetadata.builder().name("old.png").user(user(1L, "GUEST").getUser()).version(1000).isPublic(true).build();
        when(repository.findById(10L)).thenReturn(Optional.of(file));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void uploadKeepsSelectedProject() throws Exception {
        when(projects.findById(5L)).thenReturn(Optional.of(new Project("castle", null)));
        when(discordService.upload(any())).thenReturn(new DiscordUploadResponse("url", "1"));

        assertEquals("castle", service.upload(UPLOAD, metadata(5L), user(1L, "GUEST")).getProject().getName());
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
                "list.txt", "text/plain", new byte[]{1, 2}, 1001, new Project("castle", null), user(1L, "GUEST"));

        verify(discordService).upload("list.txt", new byte[]{1, 2});
        assertEquals("castle", saved.getProject().getName());
        assertEquals(1001, saved.getVersion());
        assertEquals(2, saved.getSize());
        assertTrue(saved.getIsPublic());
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
