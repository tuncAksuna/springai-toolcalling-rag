package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.config.QueryPlanPolicy;
import com.tuncode.springai.application.exception.QueryPlanRejectedException;
import com.tuncode.springai.application.model.LawsuitFilter;
import com.tuncode.springai.application.model.LawsuitSearchRequest;
import com.tuncode.springai.application.model.LawsuitSort;
import com.tuncode.springai.application.model.QueryPlanPolicyDefinition;
import com.tuncode.springai.application.model.enums.EnumLawsuitField;
import com.tuncode.springai.application.model.enums.EnumLogicalOperator;
import com.tuncode.springai.application.model.enums.EnumQueryPlanViolation;
import com.tuncode.springai.application.util.FieldConstraints;
import com.tuncode.springai.application.util.QueryPlanChecks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

/**
 * Validates the search plan the model proposed for search_lawsuits, before any record reservation or DB query.
 * Field whitelisting comes from EnumLawsuitField; this layer checks values, plan consistency and paging cost.
 */
@Slf4j
@Component
public class QueryPlanValidator {

    private final QueryPlanPolicyDefinition policy;

    public QueryPlanValidator(QueryPlanPolicy queryPlanPolicy) {
        this.policy = queryPlanPolicy.getDefinition();
    }

    public String policyVersion() {
        return policy.version();
    }

    // requestedRecordCount: from the intent classification of the user's own prompt, null when not stated.
    public LawsuitSearchRequest validate(LawsuitSearchRequest request, Integer requestedRecordCount) {
        try {
            Map<EnumLawsuitField, FieldConstraints> constraints = new EnumMap<>(EnumLawsuitField.class);
            Set<String> keys = new HashSet<>();
            for (LawsuitFilter filter : request.filters()) {
                QueryPlanChecks.checkArity(filter);
                List<BigDecimal> numbers = new ArrayList<>();
                List<String> canonical = new ArrayList<>();
                for (String value : filter.values()) {
                    if (filter.field().getJavaType() == String.class)
                        QueryPlanChecks.text(value, filter.operator(), policy);
                    else numbers.add(QueryPlanChecks.numeric(value, filter.field(), policy));
                    canonical.add(QueryPlanChecks.canonical(value, filter.field()));
                }
                if (new HashSet<>(canonical).size() != canonical.size())
                    throw QueryPlanChecks.reject(EnumQueryPlanViolation.DUPLICATE_VALUE);
                if (!keys.add(QueryPlanChecks.key(filter, canonical)))
                    throw QueryPlanChecks.reject(EnumQueryPlanViolation.DUPLICATE_FILTER);
                constraints.computeIfAbsent(filter.field(), field -> new FieldConstraints())
                        .add(filter.operator(), numbers, filter.values());
            }
            // Under OR a single impossible filter only adds nothing; under AND it empties the whole result.
            if (request.logicalOperator() == EnumLogicalOperator.AND
                    && constraints.values().stream().anyMatch(FieldConstraints::contradictory))
                throw QueryPlanChecks.reject(EnumQueryPlanViolation.CONTRADICTORY_FILTERS);

            Set<EnumLawsuitField> sortFields = EnumSet.noneOf(EnumLawsuitField.class);
            for (LawsuitSort sort : request.sorts()) {
                if (sort == null) throw QueryPlanChecks.reject(EnumQueryPlanViolation.INVALID_FILTER);
                if (!sortFields.add(sort.field()))
                    throw QueryPlanChecks.reject(EnumQueryPlanViolation.DUPLICATE_SORT_FIELD);
            }

            int size = request.size();
            if (policy.limitSizeToRequestedRecordCount() && requestedRecordCount != null && requestedRecordCount > 0
                    && requestedRecordCount < size) {
                log.info("Search page size lowered to the requested record count. from={}, to={}",
                        size, requestedRecordCount);
                size = requestedRecordCount;
            }
            if ((long) (request.page() + 1) * size > policy.maxResultWindow())
                throw QueryPlanChecks.reject(EnumQueryPlanViolation.RESULT_WINDOW_EXCEEDED);

            return size == request.size() ? request : new LawsuitSearchRequest(request.filters(),
                    request.logicalOperator(), request.sorts(), request.page(), size);
        } catch (QueryPlanRejectedException exception) {
            log.warn("Search plan rejected. Violation: {}, Policy: {}", exception.getViolation(), policy.version());
            throw exception;
        }
    }
}
