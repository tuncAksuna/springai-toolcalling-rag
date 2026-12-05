package com.tuncode.springai.infrastructure.adapter;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.service.port.out.LawsuitPersistencePort;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import com.tuncode.springai.infrastructure.mapper.LawsuitPersistenceMapper;
import com.tuncode.springai.infrastructure.repository.LawsuitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
public class LawsuitCommandPortAdapter implements LawsuitPersistencePort {

    private final LawsuitRepository repository;
    private final LawsuitPersistenceMapper mapper;

    @Override
    public Page<LawsuitDto> findAll(Specification<LawsuitEntity> specification, Pageable pageable) {
        return repository.findAll(specification, pageable).map(mapper::toDto);
    }

    @Override
    public LawsuitDto findByFileNo(String fileNo) {
        LawsuitEntity entity = repository.findByFileNo(fileNo)
                .orElseThrow(() -> new IllegalArgumentException("Lawsuit not found"));
        return mapper.toDto(entity);
    }

    @Override
    public List<LawsuitDto> findByFinalizedAmountLessThan(BigDecimal finalizedAmount) {
        List<LawsuitEntity> entityList = repository.findByFinalizedAmountLessThan(finalizedAmount);
        return entityList.stream().map(mapper::toDto).toList();
    }

    @Override
    public List<LawsuitDto> findByPaidAmountBetween(BigDecimal minAmount, BigDecimal maxAmount) {
        List<LawsuitEntity> entityList = repository.findByPaidAmountBetween(minAmount, maxAmount);
        return entityList.stream().map(mapper::toDto).toList();
    }

    @Override
    public List<LawsuitDto> findByPaidAmountGreaterThan(BigDecimal paidAmount) {
        List<LawsuitEntity> entityList = repository.findByPaidAmountGreaterThan(paidAmount);
        return entityList.stream().map(mapper::toDto).toList();
    }
}
