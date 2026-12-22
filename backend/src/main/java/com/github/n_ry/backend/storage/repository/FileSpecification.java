package com.github.n_ry.backend.storage.repository;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.service.FileAccessPolicy;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


public class FileSpecification {
    /** 閲覧できるファイルの条件（FileAccessPolicy.canView と同じ） */
    private Predicate visibleTo(SecurityUser currentUser, Root<FileMetadata> root, CriteriaBuilder builder) {
        if (FileAccessPolicy.isAdmin(currentUser)) {
            return builder.conjunction();
        }

        return builder.or(
                builder.isTrue(root.get("isPublic")),
                builder.equal(root.get("user").get("id"), currentUser.getUser().getId())
        );
    }

    /** 大文字と小文字は区別しない。like と違い、ファイル名によく使う _ や % もそのままの文字として探せる */
    public Specification<FileMetadata> nameContains(String name) {
        if (StringUtils.isEmpty(name)) return null;

        String keyword = name.toLowerCase(Locale.ROOT);
        return (root, query, builder) ->
                builder.greaterThan(builder.locate(builder.lower(root.get("name")), keyword), 0);
    }

    /**
     * 版のまとまりごとに、条件に合う中で最新の版だけを残す。
     * 最新の版が条件に合わなくても、合う版があればそのまとまりは表示する。
     * 同じ番号の版が複数あるときは、あとから登録したほうを残す
     */
    private Specification<FileMetadata> latestPerSeries(Specification<FileMetadata> conditions) {
        return (root, query, builder) -> {
            Subquery<Long> newer = query.subquery(Long.class);
            Root<FileMetadata> other = newer.from(FileMetadata.class);
            Expression<Integer> version = builder.coalesce(root.get("version"), 0);
            Expression<Integer> otherVersion = builder.coalesce(other.get("version"), 0);

            newer.select(other.get("id")).where(
                    builder.equal(other.get("seriesId"), root.get("seriesId")),
                    conditions.toPredicate(other, query, builder),
                    builder.or(
                            builder.greaterThan(otherVersion, version),
                            builder.and(
                                    builder.equal(otherVersion, version),
                                    builder.greaterThan(other.get("id"), root.get("id"))
                            )
                    )
            );

            return builder.not(builder.exists(newer));
        };
    }

    public Specification<FileMetadata> tagsContainAll(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        } else {
            return (root, query, builder) -> {
                List<Predicate> predicates = new ArrayList<>();

                for (String tag : tags) {
                    // array_position の結果が 0 より大きい（存在する）ことをチェック
                    predicates.add(builder.greaterThan(
                            builder.function("array_position", Integer.class, root.get("tags"), builder.literal(tag)),
                            0
                    ));
                }

                return builder.and(predicates.toArray(new Predicate[0]));
            };
        }
    }

    public Specification<FileMetadata> uploadedBy(String username) {
        if (StringUtils.isEmpty(username)) return null;

        return (root, query, builder) -> builder.equal(root.get("user").get("username"), username);
    }

    public Specification<FileMetadata> inProject(Long projectId) {
        if (projectId == null) return null;

        return (root, query, builder) -> builder.equal(root.get("project").get("id"), projectId);
    }

    public Specification<FileMetadata> withConditions(String search, FileFilterDto filter, SecurityUser currentUser) {
        List<String> tags = (filter != null) ? filter.getTagList() : null;

        Specification<FileMetadata> spec = (root, query, builder) -> visibleTo(currentUser, root, builder);

        Specification<FileMetadata> nameSpec = nameContains(search);
        if (nameSpec != null) {
            spec = spec.and(nameSpec);
        }

        Specification<FileMetadata> tagsSpec = tagsContainAll(tags);
        if (tagsSpec != null) {
            spec = spec.and(tagsSpec);
        }

        Specification<FileMetadata> uploaderSpec = uploadedBy(filter != null ? filter.uploader() : null);
        if (uploaderSpec != null) {
            spec = spec.and(uploaderSpec);
        }

        Specification<FileMetadata> projectSpec = inProject(filter != null ? filter.projectId() : null);
        if (projectSpec != null) {
            spec = spec.and(projectSpec);
        }

        return isLatestOnly(filter) ? spec.and(latestPerSeries(spec)) : spec;
    }

    /** 一覧で版のまとまりごとに 1 行にするか */
    public static boolean isLatestOnly(FileFilterDto filter) {
        return filter != null && "LATEST".equalsIgnoreCase(filter.version());
    }
}
