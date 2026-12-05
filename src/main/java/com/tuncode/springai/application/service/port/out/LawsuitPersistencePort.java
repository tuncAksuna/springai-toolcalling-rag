package com.tuncode.springai.application.service.port.out;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;

public interface LawsuitPersistencePort {

    Page<LawsuitDto> findAll(Specification<LawsuitEntity> specification, Pageable pageable);

    LawsuitDto findByFileNo(String fileNo);

    List<LawsuitDto> findByFinalizedAmountLessThan(BigDecimal finalizedAmount);

    List<LawsuitDto> findByPaidAmountBetween(BigDecimal minAmount, BigDecimal maxAmount);

    List<LawsuitDto> findByPaidAmountGreaterThan(BigDecimal paidAmount);

}
