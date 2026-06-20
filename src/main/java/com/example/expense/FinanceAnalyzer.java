package com.example.expense;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class FinanceAnalyzer {
    private FinanceAnalyzer() {
    }

    static ExpenseSummary summarize(List<ExpenseTransaction> transactions) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();

        for (ExpenseTransaction transaction : transactions) {
            if ("income".equals(transaction.type())) {
                income = income.add(transaction.amount());
            } else {
                expense = expense.add(transaction.amount());
                byCategory.merge(transaction.category(), transaction.amount(), BigDecimal::add);
            }
        }

        List<String> advice = buildSmartAdvice(income, expense, byCategory);
        return new ExpenseSummary(income, expense, income.subtract(expense), byCategory, advice);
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
}
