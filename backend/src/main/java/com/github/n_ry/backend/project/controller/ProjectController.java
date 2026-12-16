package com.github.n_ry.backend.project.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.ProjectPerson;
import com.github.n_ry.backend.project.dto.ProjectRequest;
import com.github.n_ry.backend.project.dto.ProjectResponse;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.service.ProjectService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 誰が変更できるかはプロジェクトごとに違うため、SecurityConfig ではなく ProjectAccessPolicy で判定する */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {
    public record MemberRequest(ProjectMember.Role role) {}

    private final ProjectService service;

    public ProjectController(ProjectService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProjectResponse> list(@AuthenticationPrincipal SecurityUser user) {
        return service.findAll(user);
    }

    @GetMapping("/{id}")
    public ProjectResponse get(@PathVariable Long id, @AuthenticationPrincipal SecurityUser user) {
        return service.find(id, user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(@RequestBody ProjectRequest request, @AuthenticationPrincipal SecurityUser user) {
        return service.create(request, user);
    }

    @PutMapping("/{id}")
    public ProjectResponse update(
            @PathVariable Long id, @RequestBody ProjectRequest request, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.update(id, request, user);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal SecurityUser user) {
        service.delete(id, user);
    }

    @GetMapping("/{id}/member-candidates")
    public List<ProjectPerson> listCandidates(@PathVariable Long id, @AuthenticationPrincipal SecurityUser user) {
        return service.findCandidates(id, user);
    }

    @PutMapping("/{id}/members/{userId}")
    public ProjectResponse putMember(
            @PathVariable Long id,
            @PathVariable Long userId,
            @RequestBody MemberRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.putMember(id, userId, request.role(), user);
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ProjectResponse removeMember(
            @PathVariable Long id, @PathVariable Long userId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.removeMember(id, userId, user);
    }

    @PutMapping("/{id}/owner/{userId}")
    public ProjectResponse changeOwner(
            @PathVariable Long id, @PathVariable Long userId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.changeOwner(id, userId, user);
    }
}
