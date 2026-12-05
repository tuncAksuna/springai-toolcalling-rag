package com.tuncode.springai.application.model;

import java.util.List;

public record LawsuitSearchResult(
        List<LawsuitDto> content,
        long totalElements,
        int totalPages,
        int page,
        int size,
        boolean hasNext

) {
}
