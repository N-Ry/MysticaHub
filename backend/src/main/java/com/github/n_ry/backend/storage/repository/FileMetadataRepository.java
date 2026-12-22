package com.github.n_ry.backend.storage.repository;

import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.user.model.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FileMetadataRepository extends JpaRepository<FileMetadata, Long>, JpaSpecificationExecutor<FileMetadata> {
    @Query("select count(f) from FileMetadata f where f.user.id = :userId and f.isPublic = true")
    long countPublicByUser(@Param("userId") Long userId);

    /** プロジェクトを削除する前に、紐づけだけを外す */
    @Modifying
    @Query("update FileMetadata f set f.project = null where f.project.id = :projectId")
    void detachFromProject(@Param("projectId") Long projectId);

    /** 同じファイルの版。新しい版から並べる。series_id をまだ埋めていない最初の版も含める */
    @Query("""
            select f from FileMetadata f
            where f.seriesId = :seriesId or f.id = :seriesId
            order by f.version desc nulls last, f.id desc
            """)
    List<FileMetadata> findSeries(@Param("seriesId") Long seriesId);

    List<FileMetadata> findBySeriesIdIn(Collection<Long> seriesIds);

    /**
     * 名前が prefix で始まる、閲覧できるファイル（条件は FileAccessPolicy.canView と同じ）。
     * like と違い、名前に含まれる _ や % もそのままの文字として比べる
     */
    @Query("""
            SELECT f FROM FileMetadata f
            WHERE locate(:prefix, LOWER(f.name)) = 1
              AND (:isAdmin = true OR f.isPublic = true OR f.user.id = :userId)
            ORDER BY f.id DESC
            """)
    List<FileMetadata> findVisibleByNamePrefix(
            @Param("prefix") String prefix,
            @Param("userId") Long userId,
            @Param("isAdmin") boolean isAdmin,
            Pageable pageable
    );

    /**
     * series_id ができる前のファイルを、これまでと同じく名前（とプロジェクト）が同じものでまとめる。
     * 起動のたびに呼ばれるため、埋まっていない行だけを対象にする
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            update files f set series_id = (
                select min(g.id) from files g
                where g.name = f.name and g.project_id is not distinct from f.project_id
            )
            where f.series_id is null
            """)
    int fillMissingSeries();

    // 検索サジェスト用：プレフィックスで前方一致検索（重複排除、大文字小文字区別なし）
    // 閲覧できないファイルの名前は含めない（条件は FileAccessPolicy.canView と同じ）
    @Query("""
            SELECT DISTINCT f.name FROM FileMetadata f
            WHERE LOWER(f.name) LIKE LOWER(CONCAT(:prefix, '%'))
              AND (:isAdmin = true OR f.isPublic = true OR f.user.id = :userId)
            ORDER BY f.name ASC
            """)
    List<String> findDistinctNamesByPrefix(
            @Param("prefix") String prefix,
            @Param("userId") Long userId,
            @Param("isAdmin") boolean isAdmin,
            Pageable pageable
    );

    // 閲覧できるファイルがある投稿者だけを返す（条件は FileAccessPolicy.canView と同じ）
    // 絞り込みにはユーザーネームを使うため、まだ作成していない人は含めない
    @Query("""
            SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles
            WHERE u.username IS NOT NULL
              AND EXISTS (
                  SELECT f.id FROM FileMetadata f
                  WHERE f.user = u AND (:isAdmin = true OR f.isPublic = true OR u.id = :userId)
              )
            ORDER BY u.username ASC
            """)
    List<User> findUploaders(@Param("userId") Long userId, @Param("isAdmin") boolean isAdmin);
}
