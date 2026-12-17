package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.project.model.RoadmapEdge;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 1 つのプロジェクトの項目と順番。保存していない状態（達成、前の作業待ち）を求める */
class RoadmapGraph {
    private final Map<Long, RoadmapNode> nodes = new HashMap<>();
    private final Map<Long, Set<Long>> predecessors = new HashMap<>();
    private final Map<Long, Boolean> milestones = new HashMap<>();
    private final Set<Long> unfilled;

    /** @param unfilled ファイルの数が揃っていない入力がある項目の ID */
    RoadmapGraph(Collection<RoadmapNode> nodes, Collection<RoadmapEdge> edges, Set<Long> unfilled) {
        this.unfilled = unfilled;
        nodes.forEach(node -> this.nodes.put(node.getId(), node));
        edges.forEach(edge -> predecessors
                .computeIfAbsent(edge.getTarget().getId(), id -> new HashSet<>())
                .add(edge.getSource().getId()));
    }

    /** 前の項目が無いマイルストーンは、達成にしない */
    boolean isDone(Long id) {
        RoadmapNode node = nodes.get(id);
        if (node.type() != Type.MILESTONE) {
            return node.isDone();
        }

        // マイルストーンが続くと同じ項目を何度もたどるため、結果を覚えておく
        Boolean known = milestones.get(id);
        if (known == null) {
            known = isFilled(id) && !predecessorsOf(id).isEmpty() && predecessorsOf(id).stream().allMatch(this::isDone);
            milestones.put(id, known);
        }
        return known;
    }

    boolean isFilled(Long id) {
        return !unfilled.contains(id);
    }

    boolean isWaiting(Long id) {
        return !isDone(id) && !arePredecessorsDone(id);
    }

    boolean arePredecessorsDone(Long id) {
        return predecessorsOf(id).stream().allMatch(this::isDone);
    }

    /** source から target への順番を加えると循環するか。source の前をさかのぼって target に着けば循環する */
    boolean wouldLoop(Long sourceId, Long targetId) {
        Deque<Long> remaining = new ArrayDeque<>(List.of(sourceId));
        Set<Long> visited = new HashSet<>();

        while (!remaining.isEmpty()) {
            Long id = remaining.pop();
            if (id.equals(targetId)) return true;
            if (visited.add(id)) remaining.addAll(predecessorsOf(id));
        }
        return false;
    }

    Set<Long> predecessorsOf(Long id) {
        return predecessors.getOrDefault(id, Set.of());
    }
}
