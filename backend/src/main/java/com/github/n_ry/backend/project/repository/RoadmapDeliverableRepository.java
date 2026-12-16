package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.RoadmapDeliverable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RoadmapDeliverableRepository extends JpaRepository<RoadmapDeliverable, Long> {
    @Query("select d from RoadmapDeliverable d where d.node.project.id = :projectId order by d.id")
    List<RoadmapDeliverable> findByProject(Long projectId);

    @Modifying
    @Query("""
            delete from RoadmapDeliverable d
            where d.node.id in (select n.id from RoadmapNode n where n.project.id = :projectId)
            """)
    void deleteByProject(Long projectId);
}
