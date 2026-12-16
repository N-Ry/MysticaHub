package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.RoadmapNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RoadmapNodeRepository extends JpaRepository<RoadmapNode, Long> {
    @Query("select n from RoadmapNode n where n.project.id = :projectId order by n.id")
    List<RoadmapNode> findByProject(Long projectId);

    @Modifying
    @Query("delete from RoadmapNode n where n.project.id = :projectId")
    void deleteByProject(Long projectId);
}
