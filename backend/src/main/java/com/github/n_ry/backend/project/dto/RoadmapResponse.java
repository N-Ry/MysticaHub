package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.service.RoadmapScript;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * @param completionNodeId 完了すると、プロジェクトも完了になる項目。決めていなければ null
 * @param projectStatus    項目の完了に合わせて変わることがあるため、変更した後の状態を返す
 * @param canEdit          項目と順番を変更し、提出されたタスクを承認できるか
 */
public record RoadmapResponse(
        List<Node> nodes, List<Edge> edges, Long completionNodeId, String projectStatus, boolean canEdit
) {
    /**
     * @param waiting           前の項目が終わっていないか
     * @param canChangeStatus   着手と提出、成果物の変更、イベントの終了ができるか
     * @param allowedExtensions 成果物に使える拡張子。空なら制限しない。スクリプトでは出力するファイルの拡張子
     * @param deliverables      スクリプトでは出力したファイル
     * @param inputs            スクリプトとマイルストーンだけで使う。マイルストーンで空なら、どの項目もつなげる
     * @param script            スクリプト以外では null
     * @param submittedBy       承認待ちか完了のときだけ入る
     * @param reviewComment     差し戻しの理由。次に承認されるまで残る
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
            List<String> allowedExtensions,
            List<Deliverable> deliverables,
            List<Input> inputs,
            Script script,
            ProjectPerson submittedBy,
            Instant submittedAt,
            ProjectPerson reviewedBy,
            Instant reviewedAt,
            String reviewComment
    ) {}

    /**
     * @param canRun いま実行できるか
     * @param stale  最後に出力した後で、入力のファイルが変わったか
     * @param ranBy  最後に実行した人
     */
    public record Script(
            RoadmapScript type,
            boolean canRun,
            boolean stale,
            boolean failed,
            ProjectPerson ranBy,
            Instant ranAt
    ) {}

    /**
     * @param count   必要なファイルの数。可変なら null
     * @param fileIds つながっている項目から集まったファイルの ID
     */
    public record Input(
            Long id, String name, List<String> tags, List<String> extensions, Integer count, List<Long> fileIds
    ) {}

    public enum FileState { PUBLIC, PRIVATE, DELETED }

    /**
     * @param fileId           削除されたか、閲覧できないファイルでは null
     * @param name             閲覧できないファイルでは null
     * @param missingTags      付いていない必須のタグ。削除されたか、閲覧できないファイルでは空
     * @param extensionAllowed 使える拡張子か。削除されたか、閲覧できないファイルでは true
     */
    public record Deliverable(
            Long id, Long fileId, String name, FileState state, List<String> missingTags, boolean extensionAllowed
    ) {
        /** 全員が確認でき、項目の条件を満たしているか */
        public boolean usable() {
            return state == FileState.PUBLIC && missingTags.isEmpty() && extensionAllowed;
        }
    }

    /** @param inputId target のどの入力につながるか。入力が無い項目につながる場合は null */
    public record Edge(Long id, Long sourceId, Long targetId, Long inputId) {}
}
