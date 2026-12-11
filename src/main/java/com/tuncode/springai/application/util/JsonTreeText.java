package com.tuncode.springai.application.util;

import lombok.experimental.UtilityClass;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Stateless traversal helpers for an already parsed, depth-limited JSON tree.
 * Only String values are treated as text; numbers, booleans and field names are never scanned as text.
 */
@UtilityClass
public class JsonTreeText {

    public List<String> strings(JsonNode root) {
        List<String> out = new ArrayList<>();
        collect(root, null, out);
        return out;
    }

    public List<String> stringsOf(JsonNode root, Set<String> fields) {
        List<String> out = new ArrayList<>();
        collect(root, fields, out);
        return out;
    }

    private void collect(JsonNode node, Set<String> fields, List<String> out) {
        if (fields == null && node.isString()) out.add(node.stringValue());
        if (fields != null && node.isObject()) {
            for (var property : node.properties()) {
                if (fields.contains(property.getKey()) && property.getValue().isString())
                    out.add(property.getValue().stringValue());
            }
        }
        for (JsonNode child : node) collect(child, fields, out);
    }

    // Replaces every String value in place, in objects and in arrays.
    public void transformStrings(JsonNode node, UnaryOperator<String> transform) {
        if (node instanceof ObjectNode object) {
            for (var property : List.copyOf(object.properties())) {
                if (property.getValue().isString())
                    object.put(property.getKey(), transform.apply(property.getValue().stringValue()));
            }
        }
        if (node instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                if (array.get(i).isString())
                    array.set(i, array.stringNode(transform.apply(array.get(i).stringValue())));
            }
        }
        for (JsonNode child : node) transformStrings(child, transform);
    }

    // Field names are compared without case and underscores, so "secrecy_note" equals "secrecyNote".
    public boolean hasField(JsonNode node, Set<String> fieldNames) {
        if (node.isObject()) {
            for (var property : node.properties()) {
                String name = canonical(property.getKey());
                if (fieldNames.stream().anyMatch(field -> canonical(field).equals(name))) return true;
            }
        }
        for (JsonNode child : node) {
            if (hasField(child, fieldNames)) return true;
        }
        return false;
    }

    private String canonical(String fieldName) {
        return fieldName.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
    }
}
