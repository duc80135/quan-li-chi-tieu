package com.example.expense;

import java.math.BigDecimal;
import java.time.LocalDate;

record ExpenseTransaction(long id, LocalDate date, String type, String category, String note, BigDecimal amount, String wallet) {
    ExpenseTransaction withId(long newId) {
        return new ExpenseTransaction(newId, date, type, category, note, amount, wallet);
    }

    String toJson() {
        return "{"
            + "\"id\":" + id
            + ",\"date\":\"" + date + "\""
            + ",\"type\":\"" + JsonUtil.escape(type) + "\""
            + ",\"category\":\"" + JsonUtil.escape(category) + "\""
            + ",\"note\":\"" + JsonUtil.escape(note) + "\""
            + ",\"amount\":" + amount
            + ",\"wallet\":\"" + JsonUtil.escape(wallet) + "\""
            + "}";
    }
}
