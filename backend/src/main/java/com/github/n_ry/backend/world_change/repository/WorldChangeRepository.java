package com.github.n_ry.backend.world_change.repository;

import com.github.n_ry.backend.world_change.model.WorldChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface WorldChangeRepository extends JpaRepository<WorldChange, Long> {
    List<WorldChange> findAllByOrderByIdDesc();

    List<WorldChange> findByStatusIn(Collection<WorldChange.Status> statuses);

    List<WorldChange> findTop5ByAuthorIdOrderByIdDesc(Long authorId);

    long countByAuthorIdAndStatus(Long authorId, WorldChange.Status status);

    @Query("select coalesce(sum(c.changedBlocks), 0) from WorldChange c where c.author.id = :authorId and c.status = :status")
    long sumChangedBlocks(Long authorId, WorldChange.Status status);
}
