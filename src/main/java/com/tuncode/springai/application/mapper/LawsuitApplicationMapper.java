package com.tuncode.springai.application.mapper;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import org.springframework.stereotype.Component;

@Component
public class LawsuitApplicationMapper {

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
