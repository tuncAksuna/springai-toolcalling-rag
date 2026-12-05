package com.tuncode.springai.application.service;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.service.port.in.LawsuitChatBasicToolService;
import com.tuncode.springai.application.service.port.out.LawsuitPersistencePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LawsuitChatServiceImpl implements LawsuitChatBasicToolService {

    private final LawsuitPersistencePort persistencePort;

    @Override
    public LawsuitDto findByFileNo(String fileNo) {
        LawsuitDto lawsuit = persistencePort.findByFileNo(fileNo);
        log.info("Lawsuit with file no: {} successfully fetched", lawsuit.fileNo());
        return lawsuit;
    }

    @Override
    public List<LawsuitDto> findByFinalizedAmountLessThan(BigDecimal finalizedAmount) {
        List<LawsuitDto> lawsuitList = persistencePort.findByFinalizedAmountLessThan(finalizedAmount);
        log.info("Lawsuits with finalized amount less than: {} successfully fetched", finalizedAmount);
        return lawsuitList;
    }

    @Override
    public List<LawsuitDto> findByPaidAmountBetween(BigDecimal minAmount, BigDecimal maxAmount) {
        List<LawsuitDto> lawsuitList = persistencePort.findByPaidAmountBetween(minAmount, maxAmount);
        log.info("Lawsuits with paid amount between: {} and {} successfully fetched", minAmount, maxAmount);
        return lawsuitList;
    }

    @Override
    public List<LawsuitDto> findByPaidAmountGreaterThan(BigDecimal paidAmount) {
        List<LawsuitDto> lawsuitList = persistencePort.findByPaidAmountGreaterThan(paidAmount);
        log.info("Lawsuits with paid amount greater than: {} successfully fetched", paidAmount);
        return lawsuitList;
    }
}
