package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.dto.ProjectProgress;
import com.github.n_ry.backend.project.model.RoadmapNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RoadmapNodeRepository extends JpaRepository<RoadmapNode, Long> {
    @Query("select n from RoadmapNode n where n.project.id = :projectId order by n.id")
    List<RoadmapNode> findByProject(Long projectId);

    /** タスクが無いプロジェクトは含まない */
    @Query("""
            select new com.github.n_ry.backend.project.dto.ProjectProgress(
                n.project.id, count(n), count(case when n.status = 'DONE' then 1 end))
            from RoadmapNode n
            where n.type = 'TASK'
            group by n.project.id
            """)
    List<ProjectProgress> countTasks();

    @Query("""
            select new com.github.n_ry.backend.project.dto.ProjectProgress(
                n.project.id, count(n), count(case when n.status = 'DONE' then 1 end))
            from RoadmapNode n
            where n.type = 'TASK' and n.project.id = :projectId
            group by n.project.id
            """)
    Optional<ProjectProgress> countTasks(Long projectId);

    @Modifying
    @Query("delete from RoadmapNode n where n.project.id = :projectId")
    void deleteByProject(Long projectId);
}
