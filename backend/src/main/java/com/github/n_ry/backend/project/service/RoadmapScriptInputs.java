package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.project.dto.RoadmapInputRequest;
import com.github.n_ry.backend.project.model.RoadmapEdge;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.model.RoadmapScriptInput;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapScriptInputRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** スクリプトとマイルストーンの入力。操作できるかどうかは RoadmapService で判定する */
@Component
public class RoadmapScriptInputs {
    private final RoadmapScriptInputRepository inputs;
    private final RoadmapEdgeRepository edges;

    public RoadmapScriptInputs(RoadmapScriptInputRepository inputs, RoadmapEdgeRepository edges) {
        this.inputs = inputs;
        this.edges = edges;
    }

    /** 項目の ID ごとの入力 */
    Map<Long, List<RoadmapScriptInput>> findByNode(Long projectId) {
        return inputs.findByProject(projectId).stream()
                .collect(Collectors.groupingBy(input -> input.getNode().getId()));
    }

    /** node の内容を変えた後に呼ぶ。入力を requests に揃え、条件に合わなくなった線を別の入力へ移すか、外す */
    void update(RoadmapNode node, List<RoadmapInputRequest> requests) {
        Map<Long, RoadmapScriptInput> current = findOf(node).stream()
                .collect(Collectors.toMap(RoadmapScriptInput::getId, Function.identity()));
        List<Long> keptIds = requests.stream().map(RoadmapInputRequest::id).filter(Objects::nonNull).toList();
        // 編集している間に、ほかの人が消した入力がある
        if (!current.keySet().containsAll(keptIds)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        List<RoadmapScriptInput> removed = current.values().stream()
                .filter(input -> !keptIds.contains(input.getId()))
                .toList();
        List<RoadmapScriptInput> kept = new ArrayList<>();
        for (RoadmapInputRequest request : requests) {
            RoadmapScriptInput input = request.id() == null
                    ? new RoadmapScriptInput(node) : current.get(request.id());
            input.update(request.name().strip(), request.fileType(), request.count());
            if (request.id() == null) inputs.save(input);
            kept.add(input);
        }

        // 線が参照しているため、入力より先に外す
        edges.deleteAll(findUnsuitable(node, kept));
        inputs.deleteAll(removed);
    }

    private List<RoadmapEdge> findUnsuitable(RoadmapNode changed, List<RoadmapScriptInput> kept) {
        List<RoadmapEdge> current = edges.findByProject(changed.getProject().getId());
        List<RoadmapEdge> unsuitable = new ArrayList<>(current.stream()
                .filter(edge -> edge.getSource().getId().equals(changed.getId())
                        && edge.getInput() != null && !accepts(edge.getInput(), edge))
                .toList());

        List<RoadmapEdge> incoming = current.stream()
                .filter(edge -> edge.getTarget().getId().equals(changed.getId())).toList();
        // マイルストーンの制限をなくしたときは、つながりを残す
        if (kept.isEmpty()) {
            incoming.forEach(edge -> edge.setInput(null));
            return unsuitable;
        }

        // 制限を付けたときに、すでにあるつながりをすべて引き直さなくて済むよう、合う入力があれば移す
        for (RoadmapEdge edge : incoming) {
            if (edge.getInput() != null && contains(kept, edge.getInput()) && accepts(edge.getInput(), edge)) continue;

            edge.setInput(kept.stream()
                    .filter(input -> accepts(input, edge) && input.hasRoomFor(countSources(incoming, input) + 1))
                    .findFirst().orElse(null));
            if (edge.getInput() == null) unsuitable.add(edge);
        }
        return unsuitable;
    }

    private static boolean accepts(RoadmapScriptInput input, RoadmapEdge edge) {
        return input.accepts(RoadmapDeliverables.fileTypeOf(edge.getSource()));
    }

    private static boolean contains(List<RoadmapScriptInput> inputs, RoadmapScriptInput input) {
        return inputs.stream().anyMatch(other -> other.getId().equals(input.getId()));
    }

    private static long countSources(List<RoadmapEdge> edges, RoadmapScriptInput input) {
        return edges.stream()
                .filter(edge -> edge.getInput() != null && edge.getInput().getId().equals(input.getId()))
                .count();
    }

    /** 線を先に外してから呼ぶ */
    void removeAll(RoadmapNode node) {
        inputs.deleteAll(findOf(node));
    }

    private List<RoadmapScriptInput> findOf(RoadmapNode node) {
        return findByNode(node.getProject().getId()).getOrDefault(node.getId(), List.of());
    }
}
