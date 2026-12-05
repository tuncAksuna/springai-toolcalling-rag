package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumLawsuitField;
import com.tuncode.springai.application.model.enums.EnumSortDirection;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;

public record LawsuitSort(

        @ToolParam(description = "Field to sort by")
        EnumLawsuitField field,

        @ToolParam(description = """
                ASC for ascending order.
                DESC for descending order.
                """)
        EnumSortDirection direction
) {

    public LawsuitSort {
        if (field == null || direction == null) {
            throw new IllegalArgumentException("Invalid sort definition: field and direction must not be null");
        }
    }

    public static Sort buildSort(List<LawsuitSort> sorts) {
        if (sorts == null || sorts.isEmpty()) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (LawsuitSort sort : sorts) {
            if (sort == null) {
                throw new IllegalArgumentException(
                        "Invalid sort definition"
                );
            }

            Sort.Direction direction =
                    sort.direction() == EnumSortDirection.DESC
                            ? Sort.Direction.DESC
                            : Sort.Direction.ASC;

            orders.add(
                    new Sort.Order(
                            direction,
                            sort.field().getPropertyName()
                    )
            );
        }

        boolean containsId = orders.stream()
                .anyMatch(order -> "id".equals(order.getProperty()));
        if (!containsId) {
            orders.add(Sort.Order.asc("id"));
        }

        return Sort.by(orders);
    }
}
