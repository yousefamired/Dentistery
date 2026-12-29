package com.dentistry.audit.internal;

import java.util.Map;
import java.util.TreeMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * What is different between two versions of a record. Both are turned into JSON first, so this works for every kind of
 * record without knowing any of them.
 *
 * @param before only the values that changed, or null when the record was new
 * @param after  only the values that changed, or null when the record was removed
 */
record Differences(Map<String, Object> before, Map<String, Object> after) {

    static Differences between(Object before, Object after, JsonMapper json) {
        ObjectNode was = before == null ? null : json.valueToTree(before);
        ObjectNode is = after == null ? null : json.valueToTree(after);
        return new Differences(changed(was, is, json), changed(is, was, json));
    }

    /** Somebody pressed "save" without changing anything. */
    boolean isNothing() {
        return before != null && after != null && before.isEmpty() && after.isEmpty();
    }

    private static Map<String, Object> changed(ObjectNode one, ObjectNode other, JsonMapper json) {
        if (one == null) return null;
        var result = new TreeMap<String, Object>();
        one.properties().forEach(field -> {
            JsonNode otherValue = other == null ? null : other.get(field.getKey());
            if (!field.getKey().equals("id") && !same(field.getValue(), otherValue)) {
                result.put(field.getKey(), json.convertValue(field.getValue(), Object.class));
            }
        });
        return result;
    }

    /** 5 and 5.00 are the same amount. */
    private static boolean same(JsonNode one, JsonNode other) {
        if (one.isNumber() && other != null && other.isNumber()) {
            return one.decimalValue().compareTo(other.decimalValue()) == 0;
        }
        return one.equals(other);
    }
}
