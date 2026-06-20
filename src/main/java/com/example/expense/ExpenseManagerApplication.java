package com.example.expense;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

public class ExpenseManagerApplication {
    private static final int PORT = 8080;
    private static final ExpenseDatabase DATABASE = new ExpenseDatabase();

    public static void main(String[] args) throws Exception {
        DATABASE.initialize();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", ExpenseManagerApplication::handleHome);
        server.createContext("/api/transactions", ExpenseManagerApplication::handleTransactions);
        server.createContext("/api/summary", ExpenseManagerApplication::handleSummary);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("Expense Manager is running at http://localhost:" + PORT);
        System.out.println("Laragon MySQL database: expense_manager");
    }

    private static void handleHome(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.send(exchange, 405, "text/plain", "Method not allowed");
            return;
        }
        HttpResponses.send(exchange, 200, "text/html", page());
    }

    private static void handleTransactions(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        try {
            if ("GET".equals(method)) {
                HttpResponses.send(exchange, 200, "application/json", JsonUtil.transactionsJson(DATABASE.findAllTransactions()));
                return;
            }
            if ("POST".equals(method)) {
                ExpenseTransaction created = DATABASE.createTransaction(TransactionRequest.from(exchange.getRequestBody()));
                HttpResponses.send(exchange, 201, "application/json", created.toJson());
                return;
            }
            if ("DELETE".equals(method)) {
                DATABASE.deleteTransaction(TransactionRequest.idFromQuery(exchange.getRequestURI()));
                HttpResponses.send(exchange, 204, "application/json", "");
                return;
            }
            HttpResponses.send(exchange, 405, "application/json", "{\"message\":\"Method not allowed\"}");
        } catch (IllegalArgumentException error) {
            HttpResponses.send(exchange, 400, "application/json", "{\"message\":\"" + JsonUtil.escape(error.getMessage()) + "\"}");
        } catch (SQLException error) {
            send(exchange, 500, "application/json", "{\"message\":\"Lỗi database: " + escapeJson(error.getMessage()) + "\"}");
        }
    }

    private static void handleSummary(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponses.send(exchange, 405, "application/json", "{\"message\":\"Method not allowed\"}");
            return;
        }

        try {
            ExpenseSummary summary = FinanceAnalyzer.summarize(DATABASE.findAllTransactions());
            HttpResponses.send(exchange, 200, "application/json", summary.toJson());
        } catch (SQLException error) {
            send(exchange, 500, "application/json", "{\"message\":\"Lỗi database: " + escapeJson(error.getMessage()) + "\"}");
        }
    }

    private static Transaction createTransaction(Map<String, String> payload) {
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

        return new Transaction(
            0,
            date,
            type,
            required(payload, "category"),
            required(payload, "note"),
            amount,
            payload.getOrDefault("wallet", "Tiền mặt").trim().isEmpty()
                ? "Tiền mặt"
                : payload.getOrDefault("wallet", "Tiền mặt").trim()
        );
    }

    private static Summary summarize(List<Transaction> transactions) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();

        for (Transaction transaction : transactions) {
            if ("income".equals(transaction.type())) {
                income = income.add(transaction.amount());
            } else {
                expense = expense.add(transaction.amount());
                byCategory.merge(transaction.category(), transaction.amount(), BigDecimal::add);
            }
        }

        List<String> advice = buildSmartAdvice(income, expense, byCategory);
        return new Summary(income, expense, income.subtract(expense), byCategory, advice);
    }

    private static List<String> buildSmartAdvice(BigDecimal income, BigDecimal expense, Map<String, BigDecimal> byCategory) {
        List<String> advice = new ArrayList<>();
        if (income.compareTo(BigDecimal.ZERO) == 0) {
            advice.add("Bạn chưa nhập khoản thu. Hãy thêm tiền lương hoặc thu nhập khác để app phân tích chính xác hơn.");
            if (expense.compareTo(BigDecimal.ZERO) > 0) {
                advice.add("Hiện đã có " + money(expense) + " tiền chi nhưng chưa có khoản thu, nên app chưa đánh giá được mức an toàn của ngân sách.");
            }
            return advice;
        }

        BigDecimal balance = income.subtract(expense);
        BigDecimal recommendedSaving = income.multiply(BigDecimal.valueOf(0.2)).setScale(0, RoundingMode.HALF_UP);
        BigDecimal essentialExpense = sumCategories(byCategory, "Ăn uống", "Nhà ở", "Di chuyển", "Học tập", "Sức khỏe");
        BigDecimal flexibleExpense = sumCategories(byCategory, "Giải trí", "Mua sắm", "Khác");
        BigDecimal savingExpense = byCategory.getOrDefault("Tiết kiệm", BigDecimal.ZERO);

        int expenseRate = percent(expense, income);
        int balanceRate = percent(balance.max(BigDecimal.ZERO), income);
        int essentialRate = percent(essentialExpense, income);
        int flexibleRate = percent(flexibleExpense, income);
        int savingRate = percent(savingExpense, income);

        if (balance.compareTo(BigDecimal.ZERO) < 0) {
            advice.add("Bạn đang âm " + money(balance.abs()) + ". Cần giảm hoặc hoãn các khoản không bắt buộc trước khi phát sinh thêm chi phí.");
        } else if (balance.compareTo(recommendedSaving) >= 0) {
            advice.add("Bạn còn dư " + money(balance) + ", đạt khoảng " + balanceRate + "% thu nhập. Đây là mức tốt để tăng tiết kiệm hoặc lập quỹ dự phòng.");
        } else if (balance.compareTo(BigDecimal.ZERO) == 0) {
            advice.add("Bạn đã dùng hết toàn bộ thu nhập tháng này. Nên đặt giới hạn chi theo tuần để không bị thiếu tiền cuối tháng.");
        } else {
            advice.add("Bạn còn dư " + money(balance) + ", thấp hơn mức tiết kiệm gợi ý " + money(recommendedSaving) + ". Nên giảm chi linh hoạt để có khoản dự phòng.");
        }

        advice.add("Tổng chi hiện là " + money(expense) + ", chiếm khoảng " + expenseRate + "% tổng thu nhập " + money(income) + ".");

        if (essentialExpense.compareTo(BigDecimal.ZERO) > 0) {
            if (essentialRate > 60) {
                advice.add("Chi thiết yếu đang là " + money(essentialExpense) + " (" + essentialRate + "% thu nhập), hơi cao. Hãy kiểm tra tiền nhà, ăn uống và đi lại.");
            } else {
                advice.add("Chi thiết yếu là " + money(essentialExpense) + " (" + essentialRate + "% thu nhập), vẫn trong vùng dễ kiểm soát.");
            }
        }

        if (flexibleExpense.compareTo(BigDecimal.ZERO) > 0) {
            if (flexibleRate > 30) {
                advice.add("Chi giải trí/mua sắm/khác đang là " + money(flexibleExpense) + " (" + flexibleRate + "% thu nhập). Đây là nhóm nên cắt giảm đầu tiên.");
            } else {
                advice.add("Chi linh hoạt là " + money(flexibleExpense) + " (" + flexibleRate + "% thu nhập). Có thể giữ nếu vẫn đạt mục tiêu tiết kiệm.");
            }
        }

        if (savingExpense.compareTo(recommendedSaving) >= 0) {
            advice.add("Khoản tiết kiệm hiện là " + money(savingExpense) + ", đã đạt mục tiêu tối thiểu 20% thu nhập.");
        } else {
            advice.add("Nên hướng tới tiết kiệm khoảng " + money(recommendedSaving) + " mỗi tháng. Hiện bạn mới ghi nhận " + money(savingExpense) + " (" + savingRate + "% thu nhập).");
        }

        byCategory.entrySet().stream()
            .filter(entry -> entry.getValue().compareTo(BigDecimal.ZERO) > 0)
            .max(Map.Entry.comparingByValue())
            .ifPresent(entry -> advice.add("Danh mục tốn nhiều nhất là " + entry.getKey() + " với " + money(entry.getValue()) + ". Hãy xem khoản này có thật sự cần thiết không."));

        byCategory.entrySet().stream()
            .filter(entry -> entry.getValue().compareTo(BigDecimal.ZERO) > 0)
            .sorted(Map.Entry.<String, BigDecimal>comparingByValue(Comparator.reverseOrder()))
            .skip(1)
            .findFirst()
            .ifPresent(entry -> advice.add("Danh mục lớn thứ hai là " + entry.getKey() + " với " + money(entry.getValue()) + ", cũng nên theo dõi nếu muốn giảm tổng chi."));

        return advice;
    }

    private static BigDecimal sumCategories(Map<String, BigDecimal> byCategory, String... categories) {
        BigDecimal total = BigDecimal.ZERO;
        for (String category : categories) {
            total = total.add(byCategory.getOrDefault(category, BigDecimal.ZERO));
        }
        return total;
    }

    private static int percent(BigDecimal amount, BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) == 0) {
            return 0;
        }
        return amount.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue();
    }

    private static String money(BigDecimal amount) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,.0f đ", amount);
    }

    private static List<String> buildAdvice(BigDecimal income, BigDecimal expense, Map<String, BigDecimal> byCategory) {
        List<String> advice = new ArrayList<>();
        if (income.compareTo(BigDecimal.ZERO) == 0) {
            advice.add("Bạn chưa nhập khoản thu. Hãy thêm tiền lương hoặc thu nhập khác để app phân tích chính xác hơn.");
            return advice;
        }

        BigDecimal balance = income.subtract(expense);
        BigDecimal expenseRate = expense.multiply(BigDecimal.valueOf(100)).divide(income, 0, RoundingMode.HALF_UP);
        BigDecimal recommendedSaving = income.multiply(BigDecimal.valueOf(0.2)).setScale(0, RoundingMode.HALF_UP);

        if (balance.compareTo(BigDecimal.ZERO) < 0) {
            advice.add("Chi tiêu đang vượt thu nhập. Nên rà lại các khoản không bắt buộc trước khi phát sinh thêm chi phí.");
        } else if (expenseRate.compareTo(BigDecimal.valueOf(80)) > 0) {
            advice.add("Bạn đang dùng hơn 80% thu nhập cho chi tiêu. Nên đặt giới hạn theo tuần để tránh hụt tiền cuối tháng.");
        } else {
            advice.add("Dòng tiền tháng này đang trong vùng kiểm soát. Hãy tiếp tục ghi chép để quyết định dựa trên dữ liệu thật.");
        }

        advice.add("Mức tiết kiệm nên hướng tới tối thiểu khoảng " + recommendedSaving.toPlainString() + " đ mỗi tháng.");

        byCategory.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .ifPresent(entry -> advice.add("Danh mục tốn nhiều nhất là " + entry.getKey() + ". Hãy kiểm tra xem đây là nhu cầu bắt buộc hay có thể giảm."));

        return advice;
    }

    private static String required(Map<String, String> payload, String field) {
        String value = payload.get(field);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Thiếu thông tin: " + field);
        }
        return value.trim();
    }

    private static String transactionsJson(List<Transaction> transactions) {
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

    private static long idFromQuery(URI uri) {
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

    private static Map<String, String> parseJsonObject(String json) {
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

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        if (status == 204) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }
        exchange.close();
    }

    private static String escapeJson(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private static final class Database {
        private static final String SERVER_URL = "jdbc:mysql://localhost:3306/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh";
        private static final String URL = "jdbc:mysql://localhost:3306/expense_manager?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh";
        private static final String USER = "root";
        private static final String PASSWORD = "";

        void initialize() throws Exception {
            Class.forName("com.mysql.cj.jdbc.Driver");

            try (Connection connection = DriverManager.getConnection(SERVER_URL, USER, PASSWORD);
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE IF NOT EXISTS expense_manager CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            }

            try (Connection connection = connect(); Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        id BIGINT PRIMARY KEY AUTO_INCREMENT,
                        transaction_date DATE NOT NULL,
                        type VARCHAR(20) NOT NULL,
                        category VARCHAR(100) NOT NULL,
                        note VARCHAR(255) NOT NULL,
                        amount DECIMAL(15, 2) NOT NULL,
                        wallet VARCHAR(100) NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_transactions_date (transaction_date),
                        INDEX idx_transactions_type (type)
                    )
                    """);
            }
            seedIfEmpty();
        }

        List<Transaction> findAllTransactions() throws SQLException {
            String sql = """
                SELECT id, transaction_date AS date, type, category, note, amount, wallet
                FROM transactions
                ORDER BY transaction_date DESC, id DESC
                """;
            List<Transaction> transactions = new ArrayList<>();
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    transactions.add(mapTransaction(resultSet));
                }
            }
            return transactions;
        }

        Transaction createTransaction(Transaction transaction) throws SQLException {
            String sql = """
                INSERT INTO transactions(transaction_date, type, category, note, amount, wallet)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, transaction.date().toString());
                statement.setString(2, transaction.type());
                statement.setString(3, transaction.category());
                statement.setString(4, transaction.note());
                statement.setString(5, transaction.amount().toPlainString());
                statement.setString(6, transaction.wallet());
                statement.executeUpdate();

                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        return transaction.withId(keys.getLong(1));
                    }
                }
            }
            throw new SQLException("Không lấy được id giao dịch mới.");
        }

        void deleteTransaction(long id) throws SQLException {
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement("DELETE FROM transactions WHERE id = ?")) {
                statement.setLong(1, id);
                statement.executeUpdate();
            }
        }

        private void seedIfEmpty() throws SQLException {
            try (Connection connection = connect();
                 Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM transactions")) {
                if (resultSet.next() && resultSet.getInt(1) > 0) {
                    return;
                }
            }

            createTransaction(new Transaction(0, LocalDate.now().minusDays(8), "income", "Lương", "Lương tháng", new BigDecimal("18000000"), "Chuyển khoản"));
            createTransaction(new Transaction(0, LocalDate.now().minusDays(5), "expense", "Ăn uống", "Đi chợ và ăn trưa", new BigDecimal("1450000"), "Tiền mặt"));
            createTransaction(new Transaction(0, LocalDate.now().minusDays(3), "expense", "Nhà ở", "Tiền thuê phòng", new BigDecimal("3500000"), "Chuyển khoản"));
            createTransaction(new Transaction(0, LocalDate.now().minusDays(2), "expense", "Di chuyển", "Xăng xe và gửi xe", new BigDecimal("420000"), "Ví điện tử"));
            createTransaction(new Transaction(0, LocalDate.now().minusDays(1), "expense", "Tiết kiệm", "Quỹ khẩn cấp", new BigDecimal("2500000"), "Chuyển khoản"));
        }

        private Connection connect() throws SQLException {
            return DriverManager.getConnection(URL, USER, PASSWORD);
        }

        private Transaction mapTransaction(ResultSet resultSet) throws SQLException {
            return new Transaction(
                resultSet.getLong("id"),
                LocalDate.parse(resultSet.getString("date")),
                resultSet.getString("type"),
                resultSet.getString("category"),
                resultSet.getString("note"),
                new BigDecimal(resultSet.getString("amount")),
                resultSet.getString("wallet")
            );
        }
    }

    private record Transaction(long id, LocalDate date, String type, String category, String note, BigDecimal amount, String wallet) {
        Transaction withId(long newId) {
            return new Transaction(newId, date, type, category, note, amount, wallet);
        }

        String toJson() {
            return "{"
                + "\"id\":" + id
                + ",\"date\":\"" + date + "\""
                + ",\"type\":\"" + escapeJson(type) + "\""
                + ",\"category\":\"" + escapeJson(category) + "\""
                + ",\"note\":\"" + escapeJson(note) + "\""
                + ",\"amount\":" + amount
                + ",\"wallet\":\"" + escapeJson(wallet) + "\""
                + "}";
        }
    }

    private record Summary(BigDecimal income, BigDecimal expense, BigDecimal balance, Map<String, BigDecimal> byCategory, List<String> advice) {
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
                json.append("{\"category\":\"").append(escapeJson(entry.getKey()))
                    .append("\",\"amount\":").append(entry.getValue()).append('}');
                first = false;
            }
            json.append("],\"advice\":[");

            for (int index = 0; index < advice.size(); index++) {
                if (index > 0) {
                    json.append(',');
                }
                json.append('"').append(escapeJson(advice.get(index))).append('"');
            }
            json.append("]}");
            return json.toString();
        }
    }

    private static String page() {
        return """
<!doctype html>
<html lang="vi">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Quản lí chi tiêu có database</title>
  <style>
    :root {
      color-scheme: light;
      --ink: #172033;
      --muted: #617084;
      --line: #d8e0ea;
      --paper: #f4f7fa;
      --panel: #ffffff;
      --income: #137253;
      --expense: #bd3b30;
      --accent: #2456a6;
      --accent-2: #d89515;
      font-family: Inter, Segoe UI, Arial, sans-serif;
    }

    * { box-sizing: border-box; }
    body {
      margin: 0;
      background: var(--paper);
      color: var(--ink);
      min-width: 320px;
    }

    header {
      background: #152033;
      color: white;
      padding: 22px clamp(16px, 4vw, 48px);
      border-bottom: 4px solid var(--accent-2);
    }

    header h1 {
      margin: 0;
      font-size: clamp(24px, 4vw, 40px);
      line-height: 1.1;
      letter-spacing: 0;
    }

    header p {
      margin: 8px 0 0;
      max-width: 860px;
      color: #c9d3df;
      line-height: 1.55;
    }

    main {
      width: min(1180px, calc(100% - 32px));
      margin: 24px auto 40px;
      display: grid;
      gap: 18px;
    }

    .metrics {
      display: grid;
      grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 14px;
    }

    .metric, .panel, .transaction {
      background: var(--panel);
      border: 1px solid var(--line);
      border-radius: 8px;
      box-shadow: 0 12px 24px rgba(24, 33, 47, 0.06);
    }

    .metric {
      padding: 16px;
      min-height: 108px;
    }

    .metric span {
      display: block;
      color: var(--muted);
      font-size: 13px;
      margin-bottom: 8px;
    }

    .metric strong {
      font-size: clamp(20px, 3vw, 30px);
      line-height: 1.2;
      overflow-wrap: anywhere;
    }

    .workspace {
      display: grid;
      grid-template-columns: minmax(280px, 380px) minmax(0, 1fr);
      gap: 18px;
      align-items: start;
    }

    .panel {
      padding: 18px;
    }

    h2 {
      margin: 0 0 14px;
      font-size: 19px;
      letter-spacing: 0;
    }

    form {
      display: grid;
      gap: 12px;
    }

    label {
      display: grid;
      gap: 6px;
      color: var(--muted);
      font-size: 13px;
      font-weight: 600;
    }

    input, select {
      width: 100%;
      min-height: 42px;
      border: 1px solid #c8d1dc;
      border-radius: 6px;
      padding: 10px 12px;
      font: inherit;
      color: var(--ink);
      background: white;
    }

    button {
      border: 0;
      border-radius: 6px;
      min-height: 42px;
      padding: 10px 14px;
      background: var(--accent);
      color: white;
      font-weight: 700;
      cursor: pointer;
    }

    button:hover { background: #1c4688; }
    .danger { background: #a7332d; }
    .danger:hover { background: #842620; }

    .toolbar {
      display: flex;
      gap: 10px;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 12px;
    }

    .toolbar select {
      max-width: 210px;
    }

    .list {
      display: grid;
      gap: 10px;
    }

    .transaction {
      display: grid;
      grid-template-columns: 110px minmax(0, 1fr) auto auto;
      gap: 14px;
      align-items: center;
      padding: 14px;
    }

    .date {
      color: var(--muted);
      font-size: 13px;
      white-space: nowrap;
    }

    .detail strong, .detail small {
      display: block;
      overflow-wrap: anywhere;
    }

    .detail small {
      color: var(--muted);
      margin-top: 4px;
      line-height: 1.4;
    }

    .amount {
      font-weight: 800;
      text-align: right;
      white-space: nowrap;
    }

    .amount.income { color: var(--income); }
    .amount.expense { color: var(--expense); }

    .analytics {
      display: grid;
      grid-template-columns: minmax(0, 1fr) minmax(280px, 420px);
      gap: 18px;
    }

    .bars, .advice-list {
      display: grid;
      gap: 10px;
      margin-top: 12px;
    }

    .bar-row {
      display: grid;
      gap: 6px;
    }

    .bar-meta {
      display: flex;
      justify-content: space-between;
      gap: 12px;
      font-size: 13px;
      color: var(--muted);
    }

    .bar {
      height: 12px;
      border-radius: 999px;
      background: #e8edf3;
      overflow: hidden;
    }

    .bar i {
      display: block;
      height: 100%;
      width: var(--width);
      background: var(--accent-2);
    }

    .advice {
      border-left: 4px solid var(--accent);
      background: #f7fafe;
      border-radius: 6px;
      padding: 12px 14px;
      line-height: 1.5;
    }

    @media (max-width: 900px) {
      .metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .workspace, .analytics { grid-template-columns: 1fr; }
    }

    @media (max-width: 620px) {
      main { width: min(100% - 20px, 1180px); }
      .metrics { grid-template-columns: 1fr; }
      .transaction {
        grid-template-columns: 1fr;
        align-items: start;
      }
      .amount { text-align: left; }
      .toolbar { align-items: stretch; }
      .toolbar select { max-width: none; }
    }
  </style>
</head>
<body>
  <header>
    <h1>Quản lí chi tiêu cá nhân</h1>
    <p>Dữ liệu được lưu vào MySQL của Laragon, phù hợp demo đồ án: nhập lương, khoản thu, khoản chi, xem thống kê và nhận lời khuyên dựa trên dòng tiền thực tế.</p>
  </header>

  <main>
    <section class="metrics" aria-label="Tổng quan tài chính">
      <article class="metric"><span>Tổng thu</span><strong id="income">0 đ</strong></article>
      <article class="metric"><span>Tổng chi</span><strong id="expense">0 đ</strong></article>
      <article class="metric"><span>Số dư</span><strong id="balance">0 đ</strong></article>
      <article class="metric"><span>Tỉ lệ tiết kiệm</span><strong id="savingRate">0%</strong></article>
    </section>

    <section class="workspace">
      <aside class="panel">
        <h2>Thêm giao dịch</h2>
        <form id="transactionForm">
          <label>Ngày
            <input id="date" name="date" type="date" required>
          </label>
          <label>Loại
            <select id="type" name="type" required>
              <option value="expense">Chi tiền</option>
              <option value="income">Thu tiền</option>
            </select>
          </label>
          <label>Danh mục
            <select id="category" name="category" required>
              <option>Ăn uống</option>
              <option>Nhà ở</option>
              <option>Di chuyển</option>
              <option>Học tập</option>
              <option>Sức khỏe</option>
              <option>Giải trí</option>
              <option>Mua sắm</option>
              <option>Tiết kiệm</option>
              <option>Lương</option>
              <option>Thưởng</option>
              <option>Khác</option>
            </select>
          </label>
          <label>Ghi chú
            <input id="note" name="note" maxlength="80" placeholder="Ví dụ: lương tháng, tiền trọ, đi chợ" required>
          </label>
          <label>Số tiền
            <input id="amount" name="amount" type="number" min="1000" step="1000" placeholder="250000" required>
          </label>
          <label>Ví/nguồn tiền
            <select id="wallet" name="wallet">
              <option>Tiền mặt</option>
              <option>Chuyển khoản</option>
              <option>Ví điện tử</option>
              <option>Thẻ tín dụng</option>
            </select>
          </label>
          <button type="submit">Lưu vào database</button>
        </form>
      </aside>

      <section class="panel">
        <div class="toolbar">
          <h2>Giao dịch gần đây</h2>
          <select id="filter">
            <option value="all">Tất cả giao dịch</option>
            <option value="income">Chỉ khoản thu</option>
            <option value="expense">Chỉ khoản chi</option>
          </select>
        </div>
        <div id="transactions" class="list"></div>
      </section>
    </section>

    <section class="analytics">
      <div class="panel">
        <h2>Phân bổ khoản chi theo danh mục</h2>
        <div id="categoryBars" class="bars"></div>
      </div>
      <div class="panel">
        <h2>Lời khuyên tài chính</h2>
        <div id="advice" class="advice-list"></div>
      </div>
    </section>
  </main>

  <script>
    const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 });
    const form = document.querySelector('#transactionForm');
    const filter = document.querySelector('#filter');
    const today = new Date().toISOString().slice(0, 10);
    document.querySelector('#date').value = today;

    async function loadDashboard() {
      const [transactionsResponse, summaryResponse] = await Promise.all([
        fetch('/api/transactions'),
        fetch('/api/summary')
      ]);
      const transactions = await transactionsResponse.json();
      const summary = await summaryResponse.json();
      renderSummary(summary);
      renderTransactions(transactions);
      renderBars(summary.byCategory);
      renderAdvice(summary.advice);
    }

    function renderSummary(summary) {
      document.querySelector('#income').textContent = money.format(summary.income);
      document.querySelector('#expense').textContent = money.format(summary.expense);
      document.querySelector('#balance').textContent = money.format(summary.balance);
      const rate = summary.income > 0 ? Math.max(0, Math.round((summary.balance / summary.income) * 100)) : 0;
      document.querySelector('#savingRate').textContent = rate + '%';
    }

    function renderTransactions(transactions) {
      const selected = filter.value;
      const visible = selected === 'all' ? transactions : transactions.filter(item => item.type === selected);
      const container = document.querySelector('#transactions');
      container.innerHTML = visible.map(item => `
        <article class="transaction">
          <div class="date">${formatDate(item.date)}</div>
          <div class="detail">
            <strong>${escapeHtml(item.category)}</strong>
            <small>${escapeHtml(item.note)} · ${escapeHtml(item.wallet)}</small>
          </div>
          <div class="amount ${item.type}">${item.type === 'income' ? '+' : '-'}${money.format(item.amount)}</div>
          <button class="danger" type="button" onclick="removeTransaction(${item.id})">Xóa</button>
        </article>
      `).join('') || '<p>Chưa có giao dịch phù hợp.</p>';
    }

    function renderBars(items) {
      const container = document.querySelector('#categoryBars');
      const max = Math.max(...items.map(item => item.amount), 1);
      container.innerHTML = items.map(item => `
        <div class="bar-row">
          <div class="bar-meta"><strong>${escapeHtml(item.category)}</strong><span>${money.format(item.amount)}</span></div>
          <div class="bar"><i style="--width: ${Math.round(item.amount / max * 100)}%"></i></div>
        </div>
      `).join('') || '<p>Chưa có khoản chi để phân tích.</p>';
    }

    function renderAdvice(items) {
      const container = document.querySelector('#advice');
      container.innerHTML = items.map(item => `<div class="advice">${escapeHtml(item)}</div>`).join('');
    }

    function formatDate(value) {
      return new Intl.DateTimeFormat('vi-VN').format(new Date(value + 'T00:00:00'));
    }

    function escapeHtml(value) {
      return String(value).replace(/[&<>"']/g, character => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#039;'
      }[character]));
    }

    async function removeTransaction(id) {
      await fetch('/api/transactions?id=' + id, { method: 'DELETE' });
      loadDashboard();
    }

    form.addEventListener('submit', async (event) => {
      event.preventDefault();
      const data = Object.fromEntries(new FormData(form).entries());
      const response = await fetch('/api/transactions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
      });
      if (!response.ok) {
        const error = await response.json();
        alert(error.message || 'Không thể lưu giao dịch');
        return;
      }
      form.reset();
      document.querySelector('#date').value = today;
      loadDashboard();
    });

    filter.addEventListener('change', loadDashboard);
    loadDashboard();
  </script>
</body>
</html>
""";
    }
}
