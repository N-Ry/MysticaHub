package com.github.n_ry.backend.storage.repository;

import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.model.FileMetadata;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;


public class FileSpecification {
    public Specification<FileMetadata> nameContains(String name) {
        if (StringUtils.isEmpty(name)) {
            return null;
        } else {
            return (root, query, builder) -> {
                Predicate[] predicates = {
                        builder.like(root.get("name"), "%" + name + "%")
                };

                return builder.or(predicates);
            };
        }
    };

    public Specification<FileMetadata> latestVersionPerName(String versionType) {
        if (!"LATEST".equalsIgnoreCase(versionType)) {
            return null;
        } else {
            return (root, query, builder) -> {
                Subquery<Integer> subquery = query.subquery(Integer.class);
                Root<FileMetadata> subRoot = subquery.from(FileMetadata.class);
                subquery.select(builder.max(subRoot.get("version")));

                subquery.where(builder.equal(subRoot.get("name"), root.get("name")));

                return builder.equal(root.get("version"), subquery);
            };
        }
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

    public Specification<FileMetadata> withConditions(String search, FileFilterDto filter) {
        String versionType = (filter != null) ? filter.version() : null;
        List<String> tags = (filter != null) ? filter.getTagList() : null;

        Specification<FileMetadata> spec = null;

        Specification<FileMetadata> nameSpec = nameContains(search);
        if (nameSpec != null) {
            spec = nameSpec;
        }

        Specification<FileMetadata> latestSpec = latestVersionPerName(versionType);
        if (latestSpec != null) {
            spec = (spec == null) ? latestSpec : spec.and(latestSpec);
        }

        Specification<FileMetadata> tagsSpec = tagsContainAll(tags);
        if (tagsSpec != null) {
            spec = (spec == null) ? tagsSpec : spec.and(tagsSpec);
        }

        if (spec == null) {
            return (root, query, builder) -> builder.conjunction();
        }

        return spec;
    }
}
