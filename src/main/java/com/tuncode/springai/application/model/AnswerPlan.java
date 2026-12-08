package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumAnswerType;

import java.util.List;

/**
 * Typed form of the model's final structured response. Nothing in it is trusted until
 * GroundednessValidator has matched every value against the execution evidence. It has no free-text field.
 */
public record AnswerPlan(EnumAnswerType answerType,
                         String evidenceId,
                         List<LawsuitDto> records,
                         long totalElements,
                         boolean hasNext) {
}
