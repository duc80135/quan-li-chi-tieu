package com.example.expense;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

record ExpenseSummary(BigDecimal income, BigDecimal expense, BigDecimal balance, Map<String, BigDecimal> byCategory, List<String> advice) {
    String toJson() {
        StringBuilder json = new StringBuilder();
        json.append("{\"income\":").append(income)
            .append(",\"expense\":").append(expense)
            .append(",\"balance\":").append(balance)
            .append(",\"byCategory\":[");

        boolean first = true;
        for (Map.Entry<String, BigDecimal> entry : byCategory.entrySet()) {
            if (!first) {
                json.append(',');
            }
            json.append("{\"category\":\"").append(JsonUtil.escape(entry.getKey()))
                .append("\",\"amount\":").append(entry.getValue()).append('}');
            first = false;
        }
        json.append("],\"advice\":[");

        for (int index = 0; index < advice.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            json.append('"').append(JsonUtil.escape(advice.get(index))).append('"');
        }
        json.append("]}");
        return json.toString();
    }
}
