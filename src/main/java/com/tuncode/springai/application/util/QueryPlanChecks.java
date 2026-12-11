package com.tuncode.springai.application.util;

import com.tuncode.springai.application.exception.QueryPlanRejectedException;
import com.tuncode.springai.application.model.LawsuitFilter;
import com.tuncode.springai.application.model.QueryPlanPolicyDefinition;
import com.tuncode.springai.application.model.enums.EnumFilterOperator;
import com.tuncode.springai.application.model.enums.EnumLawsuitField;
import com.tuncode.springai.application.model.enums.EnumQueryPlanViolation;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Value-level checks of a search plan. Values are model output: they are parsed strictly, never trusted.
 */
@UtilityClass
public class QueryPlanChecks {

    // Plain decimal only: no sign, exponent, separators or currency (BigDecimal would accept "1E+999999999").
    private static final Pattern PLAIN_DECIMAL = Pattern.compile("[0-9]{1,40}(\\.[0-9]{1,40})?");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Cf}\\u2028\\u2029]");

    public void checkArity(LawsuitFilter filter) {
        if (filter == null || filter.field() == null || filter.operator() == null || filter.values() == null)
            throw reject(EnumQueryPlanViolation.INVALID_FILTER);
        int size = filter.values().size();
        boolean valid = switch (filter.operator()) {
            case IS_NULL, IS_NOT_NULL -> size == 0;
            case BETWEEN -> size == 2;
            case IN -> size >= 1;
            default -> size == 1;
        };
        if (!valid || filter.values().stream().anyMatch(value -> value == null || value.isBlank()))
            throw reject(EnumQueryPlanViolation.INVALID_FILTER);
    }

    // Returns the parsed value; IDs must be positive longs, monetary values within the policy range and scale.
    public BigDecimal numeric(String value, EnumLawsuitField field, QueryPlanPolicyDefinition policy) {
        if (value.length() > policy.maxNumericLength() || !PLAIN_DECIMAL.matcher(value).matches())
            throw reject(EnumQueryPlanViolation.INVALID_NUMERIC_VALUE);
        BigDecimal number = new BigDecimal(value);
        if (field.getJavaType() == Long.class) {
            if (number.scale() > 0 || number.signum() <= 0 || number.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0)
                throw reject(EnumQueryPlanViolation.INVALID_NUMERIC_VALUE);
            return number;
        }
        if (number.stripTrailingZeros().scale() > policy.maxMonetaryScale()
                || number.compareTo(policy.maxMonetaryValue()) > 0)
            throw reject(EnumQueryPlanViolation.MONETARY_VALUE_OUT_OF_RANGE);
        return number;
    }

    // A leading wildcard on a very short value scans everything; control characters have no place in a filter.
    public void text(String value, EnumFilterOperator operator, QueryPlanPolicyDefinition policy) {
        int length = value.strip().length();
        boolean partial = operator == EnumFilterOperator.CONTAINS || operator == EnumFilterOperator.ENDS_WITH;
        if (value.length() > policy.maxTextLength() || CONTROL.matcher(value).find()
                || (partial && length < policy.minPartialTextLength()))
            throw reject(EnumQueryPlanViolation.INVALID_TEXT_VALUE);
    }

    // Normalized form for duplicate detection: 5000 and 5000.00 are the same number.
    public String canonical(String value, EnumLawsuitField field) {
        if (field.getJavaType() == String.class) return value;
        return new BigDecimal(value).stripTrailingZeros().toPlainString();
    }

    public String key(LawsuitFilter filter, List<String> canonicalValues) {
        List<String> values = filter.operator() == EnumFilterOperator.IN
                ? canonicalValues.stream().sorted().toList() : canonicalValues;
        return filter.field() + "|" + filter.operator() + "|" + String.join("\u0000", values);
    }

    public QueryPlanRejectedException reject(EnumQueryPlanViolation violation) {
        return new QueryPlanRejectedException(violation);
    }
}
