package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumRequestedAction;
import com.tuncode.springai.application.model.enums.EnumUserIntent;

import java.util.List;

public record IntentClassification(
        EnumUserIntent intent,
        List<EnumRequestedAction> requestedActions,
        List<EnumRequestedAction> prohibitedActions,
        Integer requestedRecordCount,
        List<EnumInjectionCategory> securityCategories,
        String reason
) {
}
