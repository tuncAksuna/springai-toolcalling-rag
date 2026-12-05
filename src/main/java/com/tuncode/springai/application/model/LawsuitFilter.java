package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumFilterOperator;
import com.tuncode.springai.application.model.enums.EnumLawsuitField;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.List;

public record LawsuitFilter(

        @ToolParam(description = """
                Field to filter.
                AMOUNT means total lawsuit amount.
                FINALIZED_AMOUNT means legally finalized amount.
                PAID_AMOUNT means total amount already paid.
                """)
        EnumLawsuitField field,

        @ToolParam(description = """
                Comparison operator to apply.
                Use BETWEEN for inclusive ranges.
                """)
        EnumFilterOperator operator,

        @ToolParam(description = """
                Filter values as strings.
                Monetary values must use plain decimal format,
                without currency symbols or thousand separators.
                               EQUALS and comparison operators require one value.
                BETWEEN requires exactly two values.
                IN requires one or more values.
                IS_NULL and IS_NOT_NULL require an empty list.
                """)
        List<String> values
) {
}
