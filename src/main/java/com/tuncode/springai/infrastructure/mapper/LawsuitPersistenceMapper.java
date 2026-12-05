package com.tuncode.springai.infrastructure.mapper;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import org.springframework.stereotype.Component;

@Component
public class LawsuitPersistenceMapper {

    public LawsuitDto toDto(LawsuitEntity entity) {
        return new LawsuitDto(
                entity.getId(),
                entity.getFileNo(),
                entity.getTopic(),
                entity.getAmount(),
                entity.getFinalizedAmount(),
                entity.getPaidAmount()
        );
    }
}
