package com.tuncode.springai.infrastructure.util;

import com.tuncode.springai.application.model.LawsuitFilter;
import com.tuncode.springai.application.model.enums.EnumFilterOperator;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@UtilityClass
public class SpecUtil {

    public Predicate toPredicate(
            Root<LawsuitEntity> root,
            CriteriaBuilder cb,
            LawsuitFilter filter
    ) {

        SpecUtil.validateFilter(filter);

        String property = filter.field().getPropertyName();

        Class<?> type = filter.field().getJavaType();

        EnumFilterOperator operator = filter.operator();

        List<String> values = filter.values();

        Path<?> path = root.get(property);

        return switch (operator) {

            case EQUALS -> cb.equal(
                    path,
                    SpecUtil.convert(values.getFirst(), type)
            );

            case NOT_EQUALS -> cb.notEqual(
                    path,
                    SpecUtil.convert(values.getFirst(), type)
            );

            case IN -> path.in(
                    values.stream()
                            .map(value -> SpecUtil.convert(value, type))
                            .toList()
            );

            case IS_NULL -> cb.isNull(path);

            case IS_NOT_NULL -> cb.isNotNull(path);

            case CONTAINS, STARTS_WITH, ENDS_WITH -> stringPredicate(
                    root.get(property),
                    cb,
                    operator,
                    values.getFirst()
            );

            case GREATER_THAN,
                 GREATER_THAN_OR_EQUALS,
                 LESS_THAN,
                 LESS_THAN_OR_EQUALS,
                 BETWEEN -> numericPredicate(
                    root,
                    cb,
                    property,
                    type,
                    operator,
                    values
            );
        };
    }

    public Object convert(
            String value,
            Class<?> type
    ) {

        if (type == String.class) {
            return value;
        }

        if (type == BigDecimal.class) {
            return new BigDecimal(value);
        }

        if (type == Long.class) {
            return Long.valueOf(value);
        }

        throw new IllegalArgumentException(
                "Unsupported field type"
        );
    }

    public <T extends Comparable<? super T>>
    Predicate compare(
            Path<T> path,
            CriteriaBuilder cb,
            EnumFilterOperator operator,
            List<T> values
    ) {

        T first = values.getFirst();

        return switch (operator) {

            case GREATER_THAN -> cb.greaterThan(path, first);

            case GREATER_THAN_OR_EQUALS -> cb.greaterThanOrEqualTo(path, first);

            case LESS_THAN -> cb.lessThan(path, first);

            case LESS_THAN_OR_EQUALS -> cb.lessThanOrEqualTo(path, first);

            case BETWEEN -> {

                T second = values.get(1);

                if (first.compareTo(second) > 0) {
                    throw new IllegalArgumentException(
                            "Invalid BETWEEN range"
                    );
                }

                yield cb.between(path, first, second);
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported comparison operator"
            );
        };
    }

    public static Predicate numericPredicate(
            Root<LawsuitEntity> root,
            CriteriaBuilder cb,
            String property,
            Class<?> type,
            EnumFilterOperator operator,
            List<String> values
    ) {

        if (type == BigDecimal.class) {

            List<BigDecimal> numbers = values.stream()
                    .map(BigDecimal::new)
                    .toList();

            return compare(
                    root.<BigDecimal>get(property),
                    cb,
                    operator,
                    numbers
            );
        }

        if (type == Long.class) {

            List<Long> numbers = values.stream()
                    .map(Long::valueOf)
                    .toList();

            return compare(
                    root.<Long>get(property),
                    cb,
                    operator,
                    numbers
            );
        }

        throw new IllegalArgumentException(
                "Numeric operator requires a numeric field"
        );
    }

    public Predicate stringPredicate(
            Path<String> path,
            CriteriaBuilder cb,
            EnumFilterOperator operator,
            String value
    ) {

        String normalized = SpecUtil.escapeLike(
                value.toLowerCase(Locale.ROOT)
        );

        String pattern = switch (operator) {

            case CONTAINS -> "%" + normalized + "%";

            case STARTS_WITH -> normalized + "%";

            case ENDS_WITH -> "%" + normalized;

            default -> throw new IllegalArgumentException(
                    "Invalid string operator"
            );
        };

        return cb.like(
                cb.lower(path),
                pattern,
                '\\'
        );
    }

    public String escapeLike(String value) {

        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    public void validateFilter(LawsuitFilter filter) {

        if (filter == null
                || filter.field() == null
                || filter.operator() == null
                || filter.values() == null) {

            throw new IllegalArgumentException(
                    "Invalid filter definition"
            );
        }

        List<String> values = filter.values();

        if (values.size() > 50) {
            throw new IllegalArgumentException(
                    "Too many filter values"
            );
        }

        if (values.stream().anyMatch(value ->
                value == null
                        || value.isBlank()
                        || value.length() > 1020)) {

            throw new IllegalArgumentException(
                    "Invalid filter value"
            );
        }

        int size = values.size();

        switch (filter.operator()) {

            case IS_NULL, IS_NOT_NULL -> {
                if (size != 0) {
                    throw new IllegalArgumentException(
                            "Null operators require no values"
                    );
                }
            }

            case BETWEEN -> {
                if (size != 2) {
                    throw new IllegalArgumentException(
                            "BETWEEN requires two values"
                    );
                }
            }

            case IN -> {
                if (size == 0) {
                    throw new IllegalArgumentException(
                            "IN requires at least one value"
                    );
                }
            }

            default -> {
                if (size != 1) {
                    throw new IllegalArgumentException(
                            "Operator requires exactly one value"
                    );
                }
            }
        }

        Class<?> type = filter.field().getJavaType();

        switch (filter.operator()) {

            case CONTAINS, STARTS_WITH, ENDS_WITH -> {

                if (type != String.class) {
                    throw new IllegalArgumentException(
                            "Text operator requires a string field"
                    );
                }
            }

            case GREATER_THAN,
                 GREATER_THAN_OR_EQUALS,
                 LESS_THAN,
                 LESS_THAN_OR_EQUALS,
                 BETWEEN -> {

                if (type != BigDecimal.class
                        && type != Long.class) {

                    throw new IllegalArgumentException(
                            "Comparison requires a numeric field"
                    );
                }
            }

            default -> {
                // Supported for all whitelisted field types.
            }
        }
    }
}
