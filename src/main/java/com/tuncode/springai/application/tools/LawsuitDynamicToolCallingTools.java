package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.ExecutionEvidence;
import com.tuncode.springai.application.model.LawsuitSearchRequest;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.service.port.in.LawsuitChatDynamicToolService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Dynamic Tool Calling Tool for Lawsuit Searching by criteria(s)/filter(s)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LawsuitDynamicToolCallingTools {

    private final LawsuitChatDynamicToolService lawsuitChatDynamicToolService;
    private final QueryPlanValidator queryPlanValidator;

    /**
     * Prompt Example:
     * "userPrompt": "Ödenen tutarı 5000 TL'nin üzerinde, kesinleşen tutarı 40000 TL'nin altında olan davaları getir."
     * "userPrompt": "Konusu tazminat olan ve ödenen tutarı 10000 TL'den fazla olan davaları ödenen tutara göre azalan sırada ilk 5 kayıt olacak şekilde getir."
     * "userPrompt": "Ödenen tutarı 20000 TL'den fazla veya kesinleşen tutarı 10000 TL'den az olan davaları getir."
     */
    @Tool(
            name = "search_lawsuits",
            description = """
                    Searches real lawsuit records using structured
                    filters, sorting and pagination.
                    
                    Use this tool whenever the user wants to find,
                    list or search for lawsuit records.
                    
                    Available monetary fields:
                    
                    AMOUNT:
                    Total lawsuit amount.
                    
                    FINALIZED_AMOUNT:
                    Legally finalized lawsuit amount.
                    
                    PAID_AMOUNT:
                    Total amount already paid.
                    
                    All monetary values are in TRY.
                    
                    Rules:
                    - Never confuse monetary fields.
                    - Use AND for simultaneous conditions.
                    - Use OR for alternative conditions.
                    - BETWEEN includes both boundaries.
                    - Use plain decimal strings for monetary values.
                    - Use an empty list when no filters are requested.
                    - Default page is 0 and default size is 20.
                    - Maximum page size is 50.
                    - Do not invent filter values.
                    - Do not use this tool for database mutations.
                    - Do not use this tool to calculate aggregate sums.
                    - The tool supports flat AND or OR filters only.
                    """
    )
    public LawsuitSearchResult searchLawsuits(
            @ToolParam(description = """
                    Structured lawsuit search request containing
                    filters, logical operator, sorting
                    and pagination parameters.
                    """) LawsuitSearchRequest request,
            ToolContext toolContext // injected by Spring AI, not part of the LLM-visible JSON schema
    ) {
        // COMES FROM LLM: `request` was produced by the model from the tool JSON schema; it is validated by the service.
        log.info("Dynamic lawsuit search invoked. page={}, size={}", request.page(), request.size()); // no filter values
        ExecutionBudget budget = ExecutionBudget.resolve(toolContext.getContext());
        ExecutionEvidence evidence = ExecutionEvidence.resolve(toolContext.getContext());
        // Values, consistency and paging are checked before any reservation; the page size may be lowered.
        LawsuitSearchRequest plan = queryPlanValidator.validate(request, evidence.requestedRecordCount());
        int reserved = plan.size(); // the exact size the service will use
        budget.reserveRecords(reserved); // rejected before any DB query if the total record limit would be exceeded
        LawsuitSearchResult result;
        try {
            result = lawsuitChatDynamicToolService.search(plan);
        } catch (RuntimeException exception) {
            budget.releaseRecords(reserved);
            throw exception;
        }
        budget.completeRecords(reserved, result.content().size());
        return result;
    }
}
