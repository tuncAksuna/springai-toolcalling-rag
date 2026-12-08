package com.tuncode.springai.application.advisor;

import lombok.experimental.UtilityClass;
import org.springframework.core.Ordered;

@UtilityClass
public class AdvisorOrder {

    public final int INPUT_GUARDRAIL = Ordered.HIGHEST_PRECEDENCE + 100;
    public final int AUDIT = Ordered.HIGHEST_PRECEDENCE + 150;
    public final int OUTPUT_GUARDRAIL = Ordered.HIGHEST_PRECEDENCE + 250;
    public final int TOOL_CALLING = Ordered.HIGHEST_PRECEDENCE + 300;
    public final int FINAL_GENERATION = Ordered.HIGHEST_PRECEDENCE + 350;
    public final int MODEL_BUDGET = Ordered.HIGHEST_PRECEDENCE + 400;
}
