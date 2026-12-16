package com.github.n_ry.backend.storage.repository;

import com.github.n_ry.backend.storage.model.FileMetadata;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class FileSpecificationTest {
    private final FileSpecification specification = new FileSpecification();

    @Test
    void nameSearchIgnoresCaseAndKeepsUnderscoreLiteral() {
        Root<FileMetadata> root = mock();
        CriteriaQuery<?> query = mock();
        CriteriaBuilder builder = mock();
        Path<Object> name = mock();
        Expression<String> lowerName = mock();
        Expression<Integer> position = mock();
        Predicate expected = mock();
        when(root.get("name")).thenReturn(name);
        when(builder.lower((Expression<String>) (Expression<?>) name)).thenReturn(lowerName);
        when(builder.locate(lowerName, "map_v2")).thenReturn(position);
        when(builder.greaterThan(position, 0)).thenReturn(expected);

        assertSame(expected, specification.nameContains("Map_V2").toPredicate(root, query, builder));
    }

    @Test
    void emptyNameDoesNotFilter() {
        assertNull(specification.nameContains(""));
    }
}
