package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import tools.jackson.databind.JsonNode;

/**
 * Tool-specific result contract. Every tool in tool-result-policy.json needs exactly one.
 */
public interface ToolResultSchemaValidator {

    String toolName();

    // Startup check: the policy must describe the real contract.
    void verifyPolicy(ToolRule rule);

    // Throws ToolResultRejectedException when the parsed result does not match the contract.
    void validate(JsonNode root, ToolRule rule);
}
