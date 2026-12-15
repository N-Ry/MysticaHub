package com.github.n_ry.backend.world_override.repository;

import com.github.n_ry.backend.world_override.model.WorldOverride;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface WorldOverrideRepository extends JpaRepository<WorldOverride, Long> {
    List<WorldOverride> findAllByOrderByIdDesc();

    List<WorldOverride> findByStatusIn(Collection<WorldOverride.Status> statuses);
}
