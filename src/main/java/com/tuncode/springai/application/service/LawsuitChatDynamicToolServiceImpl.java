package com.tuncode.springai.application.service;

import com.tuncode.springai.application.mapper.LawsuitApplicationMapper;
import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.model.LawsuitSearchRequest;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.model.LawsuitSort;
import com.tuncode.springai.application.model.enums.EnumLogicalOperator;
import com.tuncode.springai.application.service.port.in.LawsuitChatDynamicToolService;
import com.tuncode.springai.application.service.port.out.LawsuitPersistencePort;
import com.tuncode.springai.infrastructure.specification.LawsuitSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LawsuitChatDynamicToolServiceImpl implements LawsuitChatDynamicToolService {

    private final LawsuitApplicationMapper mapper;
    private final LawsuitPersistencePort lawsuitPersistencePort;

    @Override
    public LawsuitSearchResult search(LawsuitSearchRequest request) {
        EnumLogicalOperator logicalOperator = request.logicalOperator() == null ? EnumLogicalOperator.AND
                : request.logicalOperator();

        Sort sort = LawsuitSort.buildSort(request.sorts());
        PageRequest pageable = PageRequest.of(request.page() == null ? 0 : request.page(),
                request.size() == null ? 20 : request.size(), sort);
        var specification = LawsuitSpecification.build(request.filters(), logicalOperator);

        Page<LawsuitDto> result = lawsuitPersistencePort.findAll(specification, pageable);

        return new LawsuitSearchResult(result.getContent(), result.getTotalElements(), result.getTotalPages(),
                result.getNumber(), result.getSize(), result.hasNext());
    }

}
