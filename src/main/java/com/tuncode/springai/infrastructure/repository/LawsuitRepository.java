package com.tuncode.springai.infrastructure.repository;

import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@NullMarked
@Repository
public interface LawsuitRepository extends JpaRepository<LawsuitEntity, UUID>, JpaSpecificationExecutor<LawsuitEntity> {

    Optional<LawsuitEntity> findByFileNo(String fileNo);

    List<LawsuitEntity> findByPaidAmountGreaterThan(BigDecimal paidAmount);

    List<LawsuitEntity> findByFinalizedAmountLessThan(BigDecimal finalizedAmount);

    List<LawsuitEntity> findByPaidAmountBetween(
            BigDecimal minAmount,
            BigDecimal maxAmount);
}
