package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumLogicalOperator;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.List;

public record LawsuitSearchRequest(

        @ToolParam(description = """
                List of lawsuit filters.
                Use an empty list when no filtering is requested.
                """)
        List<LawsuitFilter> filters,

        @ToolParam(description = """
                AND: all filters must match.
                OR: at least one filter must match.
                Default is AND.
                """)
        EnumLogicalOperator logicalOperator,

        @ToolParam(description = """
                Sorting instructions in priority order.
                Use an empty list for default sorting by ID.
                """)
        List<LawsuitSort> sorts,

        @ToolParam(description = """
                Zero-based page number.
                Default is 0.
                """)
        Integer page,

        @ToolParam(description = """
                Number of records per page.
                Default is 20.
                Minimum is 1 and maximum is 50.
                """)
        Integer size

) {
    public static final int DEFAULT_PAGE = 0;
    public static final int MAX_PAGE = 1000;
    public static final int DEFAULT_SIZE = 20;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 50;
    public static final int MAX_FILTERS = 10;
    public static final int MAX_SORTS = 3;

    public LawsuitSearchRequest {
        filters = (filters == null) ? List.of() : List.copyOf(filters);
        sorts = (sorts == null) ? List.of() : List.copyOf(sorts);
        logicalOperator = (logicalOperator == null) ? EnumLogicalOperator.AND : logicalOperator;
        page = (page == null) ? DEFAULT_PAGE : page;
        size = (size == null) ? DEFAULT_SIZE : size;

        if (page < 0 || page > MAX_PAGE) {
            throw new IllegalArgumentException("Page must be between 0 and " + MAX_PAGE);
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException("Page size must be between " + MIN_SIZE + " and " + MAX_SIZE);
        }
        if (filters.size() > MAX_FILTERS) {
            throw new IllegalArgumentException("Maximum " + MAX_FILTERS + " filters are allowed");
        }
        if (sorts.size() > MAX_SORTS) {
            throw new IllegalArgumentException("Maximum " + MAX_SORTS + " sorting fields are allowed");
        }
    }
}
