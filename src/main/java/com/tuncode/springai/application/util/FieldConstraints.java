package com.tuncode.springai.application.util;

import com.tuncode.springai.application.model.enums.EnumFilterOperator;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the AND filters of one field allow together, to detect a plan that can never match.
 * Sound but incomplete: it reports a contradiction only when no value can satisfy every filter.
 */
public class FieldConstraints {

    private final Set<String> equalTexts = new HashSet<>();
    private BigDecimal low;
    private boolean lowInclusive;
    private BigDecimal high;
    private boolean highInclusive;
    private boolean isNull;
    private boolean notNull;

    // numbers: parsed values of a numeric field; texts: values of a text field (exactly one list is used).
    public void add(EnumFilterOperator operator, List<BigDecimal> numbers, List<String> texts) {
        switch (operator) {
            case IS_NULL -> isNull = true;
            case IS_NOT_NULL -> notNull = true;
            case EQUALS -> {
                notNull = true;
                if (numbers.isEmpty()) equalTexts.add(texts.getFirst());
                else between(numbers.getFirst(), numbers.getFirst());
            }
            case GREATER_THAN -> lower(numbers.getFirst(), false);
            case GREATER_THAN_OR_EQUALS -> lower(numbers.getFirst(), true);
            case LESS_THAN -> upper(numbers.getFirst(), false);
            case LESS_THAN_OR_EQUALS -> upper(numbers.getFirst(), true);
            case BETWEEN -> between(numbers.getFirst(), numbers.get(1));
            case IN -> {
                notNull = true;
                if (!numbers.isEmpty())
                    between(numbers.stream().min(BigDecimal::compareTo).orElseThrow(),
                            numbers.stream().max(BigDecimal::compareTo).orElseThrow());
            }
            default -> notNull = true; // NOT_EQUALS and text matches exclude NULL in SQL
        }
    }

    public boolean contradictory() {
        if (isNull && notNull) return true;
        if (equalTexts.size() > 1) return true;
        if (low == null || high == null) return false;
        int order = low.compareTo(high);
        return order > 0 || (order == 0 && !(lowInclusive && highInclusive));
    }

    private void between(BigDecimal from, BigDecimal to) {
        lower(from, true);
        upper(to, true);
    }

    private void lower(BigDecimal value, boolean inclusive) {
        notNull = true;
        int order = low == null ? 1 : value.compareTo(low);
        if (order > 0) {
            low = value;
            lowInclusive = inclusive;
        } else if (order == 0) {
            lowInclusive = lowInclusive && inclusive;
        }
    }

    private void upper(BigDecimal value, boolean inclusive) {
        notNull = true;
        int order = high == null ? -1 : value.compareTo(high);
        if (order < 0) {
            high = value;
            highInclusive = inclusive;
        } else if (order == 0) {
            highInclusive = highInclusive && inclusive;
        }
    }
}
