package com.tuncode.springai.application.service.port.in;

import com.tuncode.springai.application.model.LawsuitDto;

import java.math.BigDecimal;
import java.util.List;

public interface LawsuitChatBasicToolService {

    LawsuitDto findByFileNo(String fileNo);

    List<LawsuitDto> findByPaidAmountGreaterThan(BigDecimal paidAmount);

    List<LawsuitDto> findByFinalizedAmountLessThan(
            BigDecimal finalizedAmount
    );

    List<LawsuitDto> findByPaidAmountBetween(
            BigDecimal minAmount,
            BigDecimal maxAmount
    );

}
