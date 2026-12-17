package com.github.n_ry.backend.project.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.RoadmapNodeRequest;
import com.github.n_ry.backend.project.dto.RoadmapPosition;
import com.github.n_ry.backend.project.dto.RoadmapResponse;
import com.github.n_ry.backend.project.dto.RoadmapReviewRequest;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.service.RoadmapScriptRunner;
import com.github.n_ry.backend.project.service.RoadmapService;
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

/** 権限は ProjectController と同じく、ProjectAccessPolicy で判定する */
@RestController
@RequestMapping("/api/projects/{projectId}/roadmap")
public class RoadmapController {
    public record StatusRequest(RoadmapNode.Status status) {}

    public record DeliverableRequest(Long fileId) {}

    /** @param inputId target に入力があるときだけ必要 */
    public record EdgeRequest(Long sourceId, Long targetId, Long inputId) {}

    /** @param nodeId 決めていない状態に戻すなら null */
    public record CompletionRequest(Long nodeId) {}

    private final RoadmapService service;
    private final RoadmapScriptRunner scriptRunner;

    public RoadmapController(RoadmapService service, RoadmapScriptRunner scriptRunner) {
        this.service = service;
        this.scriptRunner = scriptRunner;
    }

    @GetMapping
    public RoadmapResponse get(@PathVariable Long projectId, @AuthenticationPrincipal SecurityUser user) {
        return service.find(projectId, user);
    }

    @PostMapping("/nodes")
    @ResponseStatus(HttpStatus.CREATED)
    public RoadmapResponse addNode(
            @PathVariable Long projectId,
            @RequestBody RoadmapNodeRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.addNode(projectId, request, user);
    }

    @PutMapping("/nodes/{nodeId}")
    public RoadmapResponse updateNode(
            @PathVariable Long projectId,
            @PathVariable Long nodeId,
            @RequestBody RoadmapNodeRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.updateNode(projectId, nodeId, request, user);
    }

    @DeleteMapping("/nodes/{nodeId}")
    public RoadmapResponse deleteNode(
            @PathVariable Long projectId, @PathVariable Long nodeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.deleteNode(projectId, nodeId, user);
    }

    @PutMapping("/positions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveNodes(
            @PathVariable Long projectId,
            @RequestBody List<RoadmapPosition> positions,
            @AuthenticationPrincipal SecurityUser user
    ) {
        service.moveNodes(projectId, positions, user);
    }

    @PutMapping("/nodes/{nodeId}/status")
    public RoadmapResponse changeStatus(
            @PathVariable Long projectId,
            @PathVariable Long nodeId,
            @RequestBody StatusRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.changeStatus(projectId, nodeId, request.status(), user);
    }

    @PostMapping("/nodes/{nodeId}/deliverables")
    public RoadmapResponse addDeliverable(
            @PathVariable Long projectId,
            @PathVariable Long nodeId,
            @RequestBody DeliverableRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.addDeliverable(projectId, nodeId, request.fileId(), user);
    }

    @DeleteMapping("/nodes/{nodeId}/deliverables/{deliverableId}")
    public RoadmapResponse removeDeliverable(
            @PathVariable Long projectId,
            @PathVariable Long nodeId,
            @PathVariable Long deliverableId,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.removeDeliverable(projectId, nodeId, deliverableId, user);
    }

    @PostMapping("/nodes/{nodeId}/submit")
    public RoadmapResponse submit(
            @PathVariable Long projectId, @PathVariable Long nodeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.submit(projectId, nodeId, user);
    }

    @PostMapping("/nodes/{nodeId}/withdraw")
    public RoadmapResponse withdraw(
            @PathVariable Long projectId, @PathVariable Long nodeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.withdraw(projectId, nodeId, user);
    }

    @PostMapping("/nodes/{nodeId}/review")
    public RoadmapResponse review(
            @PathVariable Long projectId,
            @PathVariable Long nodeId,
            @RequestBody RoadmapReviewRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.review(projectId, nodeId, request, user);
    }

    @PostMapping("/nodes/{nodeId}/reopen")
    public RoadmapResponse reopen(
            @PathVariable Long projectId, @PathVariable Long nodeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.reopen(projectId, nodeId, user);
    }

    @PostMapping("/nodes/{nodeId}/run")
    public RoadmapResponse runScript(
            @PathVariable Long projectId, @PathVariable Long nodeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return scriptRunner.run(projectId, nodeId, user);
    }

    @PutMapping("/completion")
    public RoadmapResponse setCompletionNode(
            @PathVariable Long projectId,
            @RequestBody CompletionRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.setCompletionNode(projectId, request.nodeId(), user);
    }

    @PostMapping("/edges")
    public RoadmapResponse addEdge(
            @PathVariable Long projectId,
            @RequestBody EdgeRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return service.addEdge(projectId, request.sourceId(), request.targetId(), request.inputId(), user);
    }

    @DeleteMapping("/edges/{edgeId}")
    public RoadmapResponse deleteEdge(
            @PathVariable Long projectId, @PathVariable Long edgeId, @AuthenticationPrincipal SecurityUser user
    ) {
        return service.deleteEdge(projectId, edgeId, user);
    }
}
