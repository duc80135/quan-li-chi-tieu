package com.example.expense;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class JsonUtil {
    private JsonUtil() {
    }

    static String transactionsJson(List<ExpenseTransaction> transactions) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < transactions.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            json.append(transactions.get(index).toJson());
        }
        json.append(']');
        return json.toString();
    }

    static Map<String, String> parseObject(String json) {
        Map<String, String> values = new LinkedHashMap<>();
        String trimmed = json.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw new IllegalArgumentException("JSON không hợp lệ.");
        }

        String content = trimmed.substring(1, trimmed.length() - 1);
        for (String pair : splitTopLevel(content)) {
            String[] parts = pair.split(":", 2);
            if (parts.length == 2) {
                values.put(unquote(parts[0].trim()), unquote(parts[1].trim()));
            }
        }
        return values;
    }

    static String escape(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private static List<String> splitTopLevel(String content) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inString = false;
        boolean escaping = false;

        for (int index = 0; index < content.length(); index++) {
            char character = content.charAt(index);
            if (escaping) {
                current.append(character);
                escaping = false;
                continue;
            }
            if (character == '\\') {
                current.append(character);
                escaping = true;
                continue;
            }
            if (character == '"') {
                inString = !inString;
            }
            if (character == ',' && !inString) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        if (current.length() > 0) {
            parts.add(current.toString());
        }
        return parts;
    }

    private static String unquote(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t");
    }
}
