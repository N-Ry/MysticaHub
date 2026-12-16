package com.github.n_ry.backend.dashboard.Repository;

import com.github.n_ry.backend.dashboard.dto.ActivityRow;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_override.model.WorldOverride;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** ダッシュボード用に、複数の機能のテーブルをまたいで集計する。期間は from を含み、to を含まない */
public interface DashboardRepository extends Repository<FileMetadata, Long> {
    // ===== 最近の動き =====

    // 閲覧できないファイルは件数にも含めない（条件は FileAccessPolicy.canView と同じ）
    @Query("""
            select new com.github.n_ry.backend.dashboard.dto.ActivityRow(f.id, f.name, u.displayName, u.username, f.uploadedAt)
            from FileMetadata f left join f.user u
            where f.uploadedAt >= :from and f.uploadedAt < :to
              and (:isAdmin = true or f.isPublic = true or u.id = :userId)
            """)
    List<ActivityRow> findUploads(LocalDateTime from, LocalDateTime to, Long userId, boolean isAdmin);

    @Query("""
            select new com.github.n_ry.backend.dashboard.dto.ActivityRow(c.id, c.title, u.displayName, u.username, c.submittedAt)
            from WorldChange c join c.author u
            where c.submittedAt >= :from and c.submittedAt < :to
            """)
    List<ActivityRow> findSubmittedChanges(Instant from, Instant to);

    @Query("""
            select new com.github.n_ry.backend.dashboard.dto.ActivityRow(c.id, c.title, u.displayName, u.username, c.mergedAt)
            from WorldChange c join c.author u
            where c.mergedAt >= :from and c.mergedAt < :to
            """)
    List<ActivityRow> findMergedChanges(Instant from, Instant to);

    @Query("""
            select new com.github.n_ry.backend.dashboard.dto.ActivityRow(o.id, o.title, u.displayName, u.username, o.appliedAt)
            from WorldOverride o left join o.appliedBy u
            where o.appliedAt >= :from and o.appliedAt < :to
            """)
    List<ActivityRow> findAppliedOverrides(Instant from, Instant to);

    // ===== 対応が必要なこと =====

    /** 差し戻されて、まだ出し直していない自分の申請 */
    @Query("""
            select count(c) from WorldChange c
            where c.author.id = :userId and c.reviewer is not null
              and c.status = com.github.n_ry.backend.world_change.model.WorldChange.Status.RESERVED
            """)
    long countReturnedChanges(Long userId);

    /** 検査に落ちた自分の提案 */
    @Query("""
            select count(o) from WorldOverride o
            where o.author.id = :userId and o.errorCode is not null
              and o.status = com.github.n_ry.backend.world_override.model.WorldOverride.Status.UPLOADING
            """)
    long countFailedOverrides(Long userId);

    /** 自分の申請は自分で承認できないため、含めない */
    @Query("""
            select count(c) from WorldChange c
            where c.author.id <> :userId
              and c.status = com.github.n_ry.backend.world_change.model.WorldChange.Status.SUBMITTED
            """)
    long countReviewableChanges(Long userId);

    @Query("select count(c) from WorldChange c where c.status = :status")
    long countChanges(WorldChange.Status status);

    @Query("select count(o) from WorldOverride o where o.status = :status")
    long countOverrides(WorldOverride.Status status);

    @Query("select count(u) from User u where u.enabled = false and u.locked = false")
    long countPendingUsers();
}
