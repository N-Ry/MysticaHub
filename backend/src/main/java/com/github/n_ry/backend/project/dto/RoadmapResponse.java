package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.service.RoadmapScript;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** @param canEdit 項目と順番を変更し、提出されたタスクを承認できるか */
public record RoadmapResponse(List<Node> nodes, List<Edge> edges, boolean canEdit) {
    /**
     * @param waiting         前の項目が終わっていないか
     * @param canChangeStatus 着手と提出、成果物の変更、イベントの終了ができるか
     * @param deliverables    スクリプトでは出力したファイル
     * @param script          スクリプト以外では null
     * @param submittedBy     承認待ちか完了のときだけ入る
     * @param reviewComment   差し戻しの理由。次に承認されるまで残る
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
            boolean canChangeStatus,
            List<String> requiredTags,
            List<Deliverable> deliverables,
            Script script,
            ProjectPerson submittedBy,
            Instant submittedAt,
            ProjectPerson reviewedBy,
            Instant reviewedAt,
            String reviewComment
    ) {}

    /**
     * @param inputIds 次の実行で使うファイルの ID
     * @param canRun   いま実行できるか
     * @param stale    最後に出力した後で、入力のファイルが変わったか
     * @param ranBy    最後に実行した人
     */
    public record Script(
            RoadmapScript type,
            List<Long> inputIds,
            boolean canRun,
            boolean stale,
            boolean failed,
            ProjectPerson ranBy,
            Instant ranAt
    ) {}

    public enum FileState { PUBLIC, PRIVATE, DELETED }

    /**
     * @param fileId      削除されたか、閲覧できないファイルでは null
     * @param name        閲覧できないファイルでは null
     * @param missingTags 付いていない必須のタグ。削除されたか、閲覧できないファイルでは空
     */
    public record Deliverable(Long id, Long fileId, String name, FileState state, List<String> missingTags) {}

    public record Edge(Long id, Long sourceId, Long targetId) {}
}
