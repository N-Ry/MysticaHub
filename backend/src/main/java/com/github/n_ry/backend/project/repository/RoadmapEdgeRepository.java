package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.RoadmapEdge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RoadmapEdgeRepository extends JpaRepository<RoadmapEdge, Long> {
    @Query("select e from RoadmapEdge e where e.source.project.id = :projectId order by e.id")
    List<RoadmapEdge> findByProject(Long projectId);

    @Modifying
    @Query("""
            delete from RoadmapEdge e
            where e.source.id in (select n.id from RoadmapNode n where n.project.id = :projectId)
            """)
    void deleteByProject(Long projectId);
}
