package com.example.expense;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

final class ExpenseDatabase {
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
        normalizeLegacyVietnameseData();
    }

    List<ExpenseTransaction> findAllTransactions() throws SQLException {
        String sql = """
            SELECT id, transaction_date AS date, type, category, note, amount, wallet
            FROM transactions
            ORDER BY transaction_date DESC, id DESC
            """;
        List<ExpenseTransaction> transactions = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                transactions.add(mapTransaction(resultSet));
            }
        }
        return transactions;
    }

    ExpenseTransaction createTransaction(ExpenseTransaction transaction) throws SQLException {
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

        createTransaction(new ExpenseTransaction(0, LocalDate.now().minusDays(8), "income", "Lương", "Lương tháng", new BigDecimal("18000000"), "Chuyển khoản"));
        createTransaction(new ExpenseTransaction(0, LocalDate.now().minusDays(5), "expense", "Ăn uống", "Đi chợ và ăn trưa", new BigDecimal("1450000"), "Tiền mặt"));
        createTransaction(new ExpenseTransaction(0, LocalDate.now().minusDays(3), "expense", "Nhà ở", "Tiền thuê phòng", new BigDecimal("3500000"), "Chuyển khoản"));
        createTransaction(new ExpenseTransaction(0, LocalDate.now().minusDays(2), "expense", "Di chuyển", "Xăng xe và gửi xe", new BigDecimal("420000"), "Ví điện tử"));
        createTransaction(new ExpenseTransaction(0, LocalDate.now().minusDays(1), "expense", "Tiết kiệm", "Quỹ khẩn cấp", new BigDecimal("2500000"), "Chuyển khoản"));
    }

    private void normalizeLegacyVietnameseData() throws SQLException {
        updateText("category", "Luong", "Lương");
        updateText("category", "An uong", "Ăn uống");
        updateText("category", "Nha o", "Nhà ở");
        updateText("category", "Di chuyen", "Di chuyển");
        updateText("category", "Hoc tap", "Học tập");
        updateText("category", "Suc khoe", "Sức khỏe");
        updateText("category", "Giai tri", "Giải trí");
        updateText("category", "Mua sam", "Mua sắm");
        updateText("category", "Tiet kiem", "Tiết kiệm");
        updateText("category", "Thuong", "Thưởng");
        updateText("category", "Khac", "Khác");

        updateText("wallet", "Tien mat", "Tiền mặt");
        updateText("wallet", "Chuyen khoan", "Chuyển khoản");
        updateText("wallet", "Vi dien tu", "Ví điện tử");
        updateText("wallet", "The tin dung", "Thẻ tín dụng");

        updateText("note", "Luong thang", "Lương tháng");
        updateText("note", "Di cho va an trua", "Đi chợ và ăn trưa");
        updateText("note", "Tien thue phong", "Tiền thuê phòng");
        updateText("note", "Xang xe va gui xe", "Xăng xe và gửi xe");
        updateText("note", "Quy khan cap", "Quỹ khẩn cấp");
    }

    private void updateText(String column, String oldValue, String newValue) throws SQLException {
        String sql = "UPDATE transactions SET " + column + " = ? WHERE " + column + " = ?";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, newValue);
            statement.setString(2, oldValue);
            statement.executeUpdate();
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    private ExpenseTransaction mapTransaction(ResultSet resultSet) throws SQLException {
        return new ExpenseTransaction(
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
