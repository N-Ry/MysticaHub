package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {
    @Query("select m from ProjectMember m join fetch m.user order by m.id")
    List<ProjectMember> findAllWithUser();

    @Query("select m from ProjectMember m join fetch m.user where m.project.id = :projectId order by m.id")
    List<ProjectMember> findByProject(Long projectId);

    @Modifying
    @Query("delete from ProjectMember m where m.project.id = :projectId")
    void deleteByProject(Long projectId);
}
