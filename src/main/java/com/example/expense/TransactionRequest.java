package com.example.expense;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

final class TransactionRequest {
    private TransactionRequest() {
    }

    static ExpenseTransaction from(InputStream body) throws IOException {
        Map<String, String> payload = JsonUtil.parseObject(new String(body.readAllBytes(), StandardCharsets.UTF_8));

        LocalDate date;
        try {
            date = LocalDate.parse(required(payload, "date"));
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException("Ngày không hợp lệ.");
        }

        String type = required(payload, "type");
        if (!"income".equals(type) && !"expense".equals(type)) {
            throw new IllegalArgumentException("Loại giao dịch không hợp lệ.");
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(required(payload, "amount"));
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Số tiền không hợp lệ.");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Số tiền phải lớn hơn 0.");
        }

        String wallet = payload.getOrDefault("wallet", "Tiền mặt").trim();
        return new ExpenseTransaction(
            0,
            date,
            type,
            required(payload, "category"),
            required(payload, "note"),
            amount,
            wallet.isEmpty() ? "Tiền mặt" : wallet
        );
    }

    static long idFromQuery(URI uri) {
        String query = uri.getQuery();
        if (query == null) {
            throw new IllegalArgumentException("Thiếu id giao dịch.");
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2 && "id".equals(parts[0])) {
                try {
                    return Long.parseLong(parts[1]);
                } catch (NumberFormatException ignored) {
                    throw new IllegalArgumentException("Id giao dịch không hợp lệ.");
                }
            }
        }
        throw new IllegalArgumentException("Thiếu id giao dịch.");
    }

    private static String required(Map<String, String> payload, String field) {
        String value = payload.get(field);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Thiếu thông tin: " + field);
        }
        return value.trim();
    }
}
