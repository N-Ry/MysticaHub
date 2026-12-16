package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** @param canEdit 項目と順番を変更できるか */
public record RoadmapResponse(List<Node> nodes, List<Edge> edges, boolean canEdit) {
    /**
     * @param waiting         前の項目が終わっていないか
     * @param canChangeStatus 着手や、イベントの終了ができるか
     */
    public record Node(
            Long id,
            Type type,
            Status status,
            String title,
            String description,
            LocalDate dueDate,
            double x,
            double y,
            Instant completedAt,
            long version,
            List<ProjectPerson> assignees,
            boolean waiting,
            boolean canChangeStatus
    ) {}

    public record Edge(Long id, Long sourceId, Long targetId) {}
}
