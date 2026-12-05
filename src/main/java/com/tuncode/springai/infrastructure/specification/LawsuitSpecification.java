package com.tuncode.springai.infrastructure.specification;

import com.tuncode.springai.application.model.LawsuitFilter;
import com.tuncode.springai.application.model.enums.EnumLogicalOperator;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import com.tuncode.springai.infrastructure.util.SpecUtil;
import jakarta.persistence.criteria.Predicate;
import lombok.experimental.UtilityClass;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

@UtilityClass
public class LawsuitSpecification {

    public static Specification<LawsuitEntity> build(
            List<LawsuitFilter> filters,
            EnumLogicalOperator logicalOperator
    ) {

        return (root, query, cb) -> {

            if (filters == null || filters.isEmpty()) {
                return cb.conjunction();
            }

            Predicate[] predicates = filters.stream()
                    .map(filter -> SpecUtil.toPredicate(root, cb, filter))
                    .toArray(Predicate[]::new);

            return logicalOperator == EnumLogicalOperator.OR
                    ? cb.or(predicates)
                    : cb.and(predicates);
        };
    }

}
