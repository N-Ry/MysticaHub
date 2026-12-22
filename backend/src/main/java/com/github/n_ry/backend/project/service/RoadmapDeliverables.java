package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.RoadmapResponse.Deliverable;
import com.github.n_ry.backend.project.dto.RoadmapResponse.FileState;
import com.github.n_ry.backend.project.model.RoadmapDeliverable;
import com.github.n_ry.backend.project.model.RoadmapFileType;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.repository.RoadmapDeliverableRepository;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.FileAccessPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** タスクの成果物。操作できるかどうかは RoadmapService で判定する */
@Component
public class RoadmapDeliverables {
    private static final int FIRST_VERSION = 1000;  // ver. 1.0
    private static final int MAX_VERSION = 999_999; // ver. 999.999

    private final RoadmapDeliverableRepository deliverables;
    private final FileMetadataRepository files;

    public RoadmapDeliverables(RoadmapDeliverableRepository deliverables, FileMetadataRepository files) {
        this.deliverables = deliverables;
        this.files = files;
    }

    /** 項目が出すファイルの条件。ファイルを出さない項目では null */
    static RoadmapFileType fileTypeOf(RoadmapNode node) {
        return switch (node.type()) {
            case TASK -> new RoadmapFileType(node.getRequiredTags(), node.getAllowedExtensions());
            case SCRIPT -> new RoadmapFileType(
                    List.of(), List.of(RoadmapScript.valueOf(node.getScript()).extension()));
            case MILESTONE, EVENT -> null;
        };
    }

    /** 項目の ID ごとの成果物 */
    Map<Long, List<Deliverable>> findByNode(Long projectId, SecurityUser user) {
        List<RoadmapDeliverable> current = deliverables.findByProject(projectId);
        Map<Long, FileMetadata> filesById = findFiles(current);

        return current.stream().collect(Collectors.groupingBy(
                deliverable -> deliverable.getNode().getId(),
                Collectors.mapping(
                        deliverable -> toResponse(deliverable, filesById.get(deliverable.getFileId()), user),
                        Collectors.toList())
        ));
    }

    /** すでに追加されていれば、何もしない */
    void add(RoadmapNode node, Long fileId, SecurityUser user) {
        // 閲覧できないファイルは、存在を知られないように見つからない場合と同じにする
        FileMetadata file = files.findById(fileId)
                .filter(found -> FileAccessPolicy.canView(found, user))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (findOf(node).stream().noneMatch(deliverable -> deliverable.getFileId().equals(fileId))) {
            deliverables.save(new RoadmapDeliverable(node, file));
        }
    }

    /** 先にほかの人が外していても、結果は同じため成功とする */
    void remove(RoadmapNode node, Long deliverableId) {
        findOf(node).stream()
                .filter(deliverable -> deliverable.getId().equals(deliverableId))
                .findFirst()
                .ifPresent(deliverables::delete);
    }

    /** 指定したファイルを、渡した順に返す */
    List<FileMetadata> findFilesInOrder(List<Long> ids) {
        Map<Long, FileMetadata> filesById = files.findAllById(ids).stream()
                .collect(Collectors.toMap(FileMetadata::getId, Function.identity()));
        return ids.stream().map(filesById::get).filter(Objects::nonNull).toList();
    }

    /** 前の出力の次のバージョン。前の出力が無いか、削除されていれば 1.0 */
    int nextVersion(RoadmapNode node) {
        return findFiles(findOf(node)).values().stream()
                .map(FileMetadata::getVersion)
                .filter(Objects::nonNull)
                .max(Integer::compare)
                .map(version -> Math.min(version + 1, MAX_VERSION))
                .orElse(FIRST_VERSION);
    }

    /** 前の出力の版のまとまり。新しい出力をその次の版にするために使う。前の出力が無いか、削除されていれば null */
    Long previousSeries(RoadmapNode node) {
        List<RoadmapDeliverable> current = findOf(node);
        Map<Long, FileMetadata> filesById = findFiles(current);
        return current.stream()
                .map(deliverable -> filesById.get(deliverable.getFileId()))
                .filter(Objects::nonNull)
                .max(Comparator.comparing(FileMetadata::getVersion, Comparator.nullsFirst(Integer::compare)))
                .map(FileMetadata::resolveSeriesId)
                .orElse(null);
    }

    /** 前の出力は、成果物から外してもファイルとしては残す */
    void replace(RoadmapNode node, FileMetadata file) {
        removeAll(node);
        deliverables.save(new RoadmapDeliverable(node, file));
    }

    void removeAll(RoadmapNode node) {
        deliverables.deleteAll(findOf(node));
    }

    /** 成果物が 1 件以上あり、どれも全員が確認でき、タグと拡張子の条件を満たすか。確認できたら、いまの名前を残す */
    boolean confirmReady(RoadmapNode node) {
        List<RoadmapDeliverable> current = findOf(node);
        Map<Long, FileMetadata> filesById = findFiles(current);
        RoadmapFileType fileType = fileTypeOf(node);
        boolean confirmed = !current.isEmpty() && current.stream()
                .map(deliverable -> filesById.get(deliverable.getFileId()))
                .allMatch(file -> stateOf(file) == FileState.PUBLIC
                        && fileType.findMissingTags(file.getTags()).isEmpty()
                        && fileType.allowsExtensionOf(file.getName()));

        if (confirmed) {
            current.forEach(deliverable -> deliverable.rememberName(filesById.get(deliverable.getFileId())));
        }
        return confirmed;
    }

    private List<RoadmapDeliverable> findOf(RoadmapNode node) {
        return deliverables.findByProject(node.getProject().getId()).stream()
                .filter(deliverable -> deliverable.getNode().getId().equals(node.getId()))
                .toList();
    }

    private Map<Long, FileMetadata> findFiles(List<RoadmapDeliverable> current) {
        List<Long> ids = current.stream().map(RoadmapDeliverable::getFileId).distinct().toList();
        return files.findAllById(ids).stream()
                .collect(Collectors.toMap(FileMetadata::getId, Function.identity()));
    }

    private static Deliverable toResponse(RoadmapDeliverable deliverable, FileMetadata file, SecurityUser user) {
        FileState state = stateOf(file);
        if (file == null) {
            return new Deliverable(deliverable.getId(), null, deliverable.getName(), state, List.of(), true);
        }
        // 非公開のファイルがあることだけを伝え、名前とタグは見せない
        RoadmapFileType fileType = fileTypeOf(deliverable.getNode());
        boolean visible = FileAccessPolicy.canView(file, user);
        return new Deliverable(
                deliverable.getId(), visible ? file.getId() : null, visible ? file.getName() : null, state,
                visible ? fileType.findMissingTags(file.getTags()) : List.of(),
                !visible || fileType.allowsExtensionOf(file.getName()));
    }

    private static FileState stateOf(FileMetadata file) {
        if (file == null) return FileState.DELETED;
        return Boolean.TRUE.equals(file.getIsPublic()) ? FileState.PUBLIC : FileState.PRIVATE;
    }
}
