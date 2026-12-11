package com.tuncode.springai.application.model;

import java.util.List;

public record InjectionClassification(Boolean injection, List<Integer> flaggedIndexes) {
}
