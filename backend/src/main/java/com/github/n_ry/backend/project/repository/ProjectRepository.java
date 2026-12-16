package com.github.n_ry.backend.project.repository;

import com.github.n_ry.backend.project.model.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {
    @Query("select p from Project p left join fetch p.owner order by p.id desc")
    List<Project> findAllNewestFirst();

    /** 変更する間、同じプロジェクトへの別の変更（参加者を含む）を待たせる */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findForUpdate(Long id);
}
