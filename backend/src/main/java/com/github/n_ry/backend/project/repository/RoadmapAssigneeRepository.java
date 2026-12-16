package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.RoadmapAssignee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface RoadmapAssigneeRepository extends JpaRepository<RoadmapAssignee, Long> {
    @Query("select a from RoadmapAssignee a join fetch a.user where a.node.project.id = :projectId order by a.id")
    List<RoadmapAssignee> findByProject(Long projectId);

    /** 期日が dueDate で、まだ提出していないタスクの担当。終わったプロジェクトは除く */
    @Query("""
            select a from RoadmapAssignee a join fetch a.user join fetch a.node n join fetch n.project p
            where n.type = 'TASK' and n.status in ('TODO', 'IN_PROGRESS') and n.dueDate = :dueDate
              and p.status not in ('COMPLETED', 'CANCELLED')
            order by a.id
            """)
    List<RoadmapAssignee> findUnsubmittedDueOn(LocalDate dueDate);

    @Modifying
    @Query("""
            delete from RoadmapAssignee a
            where a.node.id in (select n.id from RoadmapNode n where n.project.id = :projectId)
            """)
    void deleteByProject(Long projectId);

    /** 参加から外れた人を、すべての担当から外す */
    @Modifying
    @Query("""
            delete from RoadmapAssignee a
            where a.user.id = :userId
              and a.node.id in (select n.id from RoadmapNode n where n.project.id = :projectId)
            """)
    void deleteByProjectAndUser(Long projectId, Long userId);
}
