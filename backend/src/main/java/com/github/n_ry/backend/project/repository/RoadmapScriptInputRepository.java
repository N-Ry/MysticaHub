package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.RoadmapScriptInput;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RoadmapScriptInputRepository extends JpaRepository<RoadmapScriptInput, Long> {
    @Query("select i from RoadmapScriptInput i where i.node.project.id = :projectId order by i.id")
    List<RoadmapScriptInput> findByProject(Long projectId);

    @Modifying
    @Query("""
            delete from RoadmapScriptInput i
            where i.node.id in (select n.id from RoadmapNode n where n.project.id = :projectId)
            """)
    void deleteByProject(Long projectId);
}
