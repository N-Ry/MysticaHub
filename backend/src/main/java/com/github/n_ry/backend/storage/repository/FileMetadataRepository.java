package com.github.n_ry.backend.storage.repository;

import com.github.n_ry.backend.storage.model.FileMetadata;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FileMetadataRepository extends JpaRepository<FileMetadata, Long>, JpaSpecificationExecutor<FileMetadata> {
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
}
