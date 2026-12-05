package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.service.port.in.LawsuitChatBasicToolService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * BASIC TOOL CALLING (not dynamic tool calling) example. The methods marked with @Tool are given to the model, and the model
 * calls them when it needs lawsuit data
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LawsuitBasicToolCallingTools {

    private final LawsuitChatBasicToolService lawsuitChatBasicToolService;

    /**
     * Prompts examples
     * "userPrompt": "Toplam ödenen tutarı 5000 TL'den fazla olan davaları getir." --> find_lawsuits_by_paid_amount_greater_than
     * "userPrompt": "Kesinleşen tutarı 10 bin TL'nin altında olan davalar hangileri?" --> find_lawsuits_by_finalized_amount_less_than
     * "userPrompt": "2026/12512 numaralı dosyanın bilgilerini getirr" --> find_lawsuit_by_file_no
     */

    @Tool(name = "find_lawsuit_by_file_no", description = """
            Finds a lawsuit by its exact file number.
            Use this tool when the user request details about a specific lawsuit file.
            """)
    public LawsuitDto findLawsuitByFileNo(
            @ToolParam(description = "Exact file no. Example 2026/12512") String fileNo) {
        log.info("find_lawsuit_by_file_no tool called with file no: {}", fileNo);
        return lawsuitChatBasicToolService.findByFileNo(fileNo);
    }

    @Tool(name = "find_lawsuits_by_paid_amount_greater_than", description = """
            Finds lawsuits whose total paid amount is
            strictly greater than the specified amount.
            
            Paid amount represents the money already paid.
            Do not confuse it with total lawsuit amount
            or finalized amount.
            
            Currency is TRY.
            Returns at most 50 lawsuit records.
            """)
    public List<LawsuitDto> findByPaidAmountGreaterThan(
            @ToolParam(description = "Exclusive minimum paid amount in TRY") BigDecimal paidAmount) {
        log.info("Tool invoked: paid_amount_greater_than, amount={}", paidAmount);
        return lawsuitChatBasicToolService.findByPaidAmountGreaterThan(paidAmount);
    }

    @Tool(name = "find_lawsuits_by_finalized_amount_less_than", description = """
            Finds lawsuits whose finalized amount is
            strictly less than the specified amount.
            
            Finalized amount represents the legally
            finalized monetary amount of the lawsuit.
            
            Currency is TRY.
            Returns at most 50 lawsuit records.
            """)
    public List<LawsuitDto> findByFinalizedAmountLessThan(
            @ToolParam(description = "Exclusive maximum finalized amount in TRY") BigDecimal finalizedAmount) {
        log.info("Tool invoked: finalized_amount_less_than, amount={}", finalizedAmount);
        return lawsuitChatBasicToolService.findByFinalizedAmountLessThan(finalizedAmount);
    }

    @Tool(name = "find_lawsuits_by_paid_amount_between", description = """
            Finds lawsuits whose total paid amount is
            between the minimum and maximum amounts,
            including both boundaries.
            
            Currency is TRY.
            Returns at most 50 lawsuit records.
            """)
    public List<LawsuitDto> findByPaidAmountBetween(
            @ToolParam(description = "Inclusive minimum paid amount in TRY") BigDecimal minAmount,
            @ToolParam(description = "Inclusive maximum paid amount in TRY") BigDecimal maxAmount) {
        log.info("Tool invoked: paid_amount_between, min={}, max={}", minAmount, maxAmount);
        return lawsuitChatBasicToolService.findByPaidAmountBetween(minAmount, maxAmount);
    }
}
