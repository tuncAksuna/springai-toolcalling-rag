package com.tuncode.springai.infrastructure.util;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;
import lombok.experimental.UtilityClass;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.support.PageableExecutionUtils;

import java.util.Arrays;
import java.util.List;

/**
 * Data minimisation at the database: the SELECT list holds only the LawsuitDto columns, so secrecy and
 * organisational columns are never read for an AI search (not even into the persistence context).
 */
@UtilityClass
public class LawsuitProjectionQuery {

    public static Page<LawsuitDto> page(EntityManager entityManager, Specification<LawsuitEntity> specification,
                                        Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        CriteriaQuery<LawsuitDto> query = cb.createQuery(LawsuitDto.class);
        Root<LawsuitEntity> root = query.from(LawsuitEntity.class);
        // Constructor order and names come from the record itself: one source for the selected columns.
        Selection<?>[] columns = Arrays.stream(LawsuitDto.class.getRecordComponents())
                .map(component -> root.get(component.getName()))
                .toArray(Selection[]::new);
        query.select(cb.construct(LawsuitDto.class, columns));
        Predicate predicate = specification.toPredicate(root, query, cb);
        if (predicate != null) query.where(predicate);
        query.orderBy(QueryUtils.toOrders(pageable.getSort(), root, cb));

        List<LawsuitDto> content = entityManager.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        return PageableExecutionUtils.getPage(content, pageable, () -> count(entityManager, specification));
    }

    private static long count(EntityManager entityManager, Specification<LawsuitEntity> specification) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<LawsuitEntity> root = query.from(LawsuitEntity.class);
        query.select(cb.count(root));
        Predicate predicate = specification.toPredicate(root, query, cb);
        if (predicate != null) query.where(predicate);
        return entityManager.createQuery(query).getSingleResult();
    }
}
