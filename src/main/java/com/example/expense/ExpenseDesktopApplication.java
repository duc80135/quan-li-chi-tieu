package com.example.expense;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

public class ExpenseDesktopApplication {
    private static final Color APP_BG = new Color(242, 246, 250);
    private static final Color HEADER_BG = new Color(27, 54, 93);
    private static final Color PANEL_BG = Color.WHITE;
    private static final Color BORDER = new Color(214, 224, 235);
    private static final Color INCOME = new Color(22, 128, 91);
    private static final Color EXPENSE = new Color(198, 67, 55);
    private static final Color PRIMARY = new Color(39, 96, 172);
    private static final Color WARNING = new Color(210, 143, 23);
    private static final Color TEXT = new Color(31, 42, 55);
    private static final Color MUTED = new Color(91, 105, 123);

    private final ExpenseDatabase database = new ExpenseDatabase();
    private final DefaultTableModel tableModel = new DefaultTableModel(
        new String[] {"ID", "Ngày", "Loại", "Danh mục", "Ghi chú", "Số tiền", "Ví"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private final JLabel incomeValue = new JLabel("0 đ");
    private final JLabel expenseValue = new JLabel("0 đ");
    private final JLabel balanceValue = new JLabel("0 đ");
    private final JTextField dateField = new JTextField(LocalDate.now().toString(), 12);
    private final JComboBox<String> typeBox = new JComboBox<>(new String[] {"Chi tiền", "Thu tiền"});
    private final JComboBox<String> categoryBox = new JComboBox<>(new String[] {
        "Ăn uống", "Nhà ở", "Di chuyển", "Học tập", "Sức khỏe", "Giải trí", "Mua sắm", "Tiết kiệm", "Lương", "Thưởng", "Khác"
    });
    private final JTextField noteField = new JTextField(18);
    private final JTextField amountField = new JTextField(12);
    private final JComboBox<String> walletBox = new JComboBox<>(new String[] {"Tiền mặt", "Chuyển khoản", "Ví điện tử", "Thẻ tín dụng"});
    private final NumberFormat moneyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("vi-VN"));

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ExpenseDesktopApplication().show());
    }

    private void show() {
        configureLookAndFeel();
        try {
            database.initialize();
        } catch (Exception error) {
            showError("Không kết nối được MySQL. Hãy bật Laragon/MySQL trước.\n" + error.getMessage());
            return;
        }

        JFrame frame = new JFrame("Quản lí chi tiêu Java Swing");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(1080, 700));
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(18, 18));
        root.setBackground(APP_BG);
        root.setBorder(new EmptyBorder(18, 18, 18, 18));
        root.add(headerPanel(), BorderLayout.NORTH);
        root.add(contentPanel(), BorderLayout.CENTER);
        root.add(formPanel(), BorderLayout.SOUTH);

        frame.setContentPane(root);
        refresh();
        frame.setVisible(true);
    }

    private void configureLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Keep the default Swing theme if the system look and feel is unavailable.
        }
        UIManager.put("Table.selectionBackground", new Color(210, 229, 255));
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("TextField.caretForeground", PRIMARY);
    }

    private JPanel headerPanel() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(HEADER_BG);
        header.setBorder(new EmptyBorder(18, 22, 18, 22));

        JLabel title = new JLabel("Quản lí chi tiêu cá nhân");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("Segoe UI", Font.BOLD, 26));

        JLabel subtitle = new JLabel("Java Swing + Laragon MySQL");
        subtitle.setForeground(new Color(201, 214, 232));
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        JPanel text = new JPanel(new GridLayout(2, 1, 0, 4));
        text.setOpaque(false);
        text.add(title);
        text.add(subtitle);

        header.add(text, BorderLayout.WEST);
        header.add(summaryPanel(), BorderLayout.EAST);
        return header;
    }

    private JPanel summaryPanel() {
        JPanel panel = new JPanel(new GridLayout(1, 3, 12, 0));
        panel.setOpaque(false);
        panel.add(metricCard("Tổng thu", incomeValue, INCOME));
        panel.add(metricCard("Tổng chi", expenseValue, EXPENSE));
        panel.add(metricCard("Số dư", balanceValue, PRIMARY));
        return panel;
    }

    private JPanel metricCard(String label, JLabel value, Color accent) {
        JPanel card = new JPanel(new BorderLayout(4, 4));
        card.setBackground(PANEL_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 5, 0, 0, accent),
            new EmptyBorder(10, 14, 10, 14)
        ));
        JLabel labelView = new JLabel(label);
        labelView.setForeground(MUTED);
        labelView.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        value.setForeground(accent);
        value.setFont(new Font("Segoe UI", Font.BOLD, 18));
        card.add(labelView, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private JPanel contentPanel() {
        JPanel panel = panelShell(new BorderLayout(0, 12));

        JLabel title = new JLabel("Danh sách giao dịch");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(TEXT);

        JButton refreshButton = coloredButton("Làm mới", PRIMARY);
        refreshButton.addActionListener(event -> refresh());

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(title, BorderLayout.WEST);
        top.add(refreshButton, BorderLayout.EAST);

        configureTable();
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(BorderFactory.createLineBorder(BORDER));
        scrollPane.getViewport().setBackground(Color.WHITE);

        panel.add(top, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private void configureTable() {
        table.setRowHeight(34);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setForeground(TEXT);
        table.setGridColor(new Color(230, 236, 243));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        table.getTableHeader().setBackground(new Color(229, 237, 247));
        table.getTableHeader().setForeground(TEXT);
        table.getColumnModel().getColumn(0).setMaxWidth(70);
        table.getColumnModel().getColumn(1).setPreferredWidth(95);
        table.getColumnModel().getColumn(2).setPreferredWidth(80);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setPreferredWidth(260);
        table.getColumnModel().getColumn(5).setPreferredWidth(130);
        table.getColumnModel().getColumn(6).setPreferredWidth(130);
        table.setDefaultRenderer(Object.class, new TransactionTableRenderer());
    }

    private JPanel formPanel() {
        JPanel panel = panelShell(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(16, 16, 16, 16)
        ));

        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 8, 6, 8);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;

        addField(panel, c, 0, "Ngày", dateField);
        addField(panel, c, 1, "Loại", typeBox);
        addField(panel, c, 2, "Danh mục", categoryBox);
        addField(panel, c, 3, "Ghi chú", noteField);
        addField(panel, c, 4, "Số tiền", amountField);
        addField(panel, c, 5, "Ví", walletBox);

        JButton saveButton = coloredButton("Lưu giao dịch", INCOME);
        saveButton.addActionListener(event -> saveTransaction());
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        panel.add(saveButton, c);

        JButton deleteButton = coloredButton("Xóa dòng chọn", EXPENSE);
        deleteButton.addActionListener(event -> deleteSelected());
        c.gridx = 2;
        panel.add(deleteButton, c);

        JButton clearButton = coloredButton("Nhập lại", WARNING);
        clearButton.addActionListener(event -> clearForm());
        c.gridx = 4;
        panel.add(clearButton, c);

        return panel;
    }

    private JPanel panelShell(java.awt.LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(PANEL_BG);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(16, 16, 16, 16)
        ));
        return panel;
    }

    private void addField(JPanel panel, GridBagConstraints c, int index, String label, Component field) {
        int column = index % 3;
        int row = index / 3;

        JLabel labelView = new JLabel(label);
        labelView.setFont(new Font("Segoe UI", Font.BOLD, 12));
        labelView.setForeground(MUTED);

        c.gridwidth = 1;
        c.weightx = 0;
        c.gridx = column * 2;
        c.gridy = row;
        panel.add(labelView, c);

        field.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        c.weightx = 1;
        c.gridx = column * 2 + 1;
        panel.add(field, c);
    }

    private JButton coloredButton(String text, Color color) {
        JButton button = new JButton(text);
        button.setBackground(color);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setPreferredSize(new Dimension(150, 38));
        return button;
    }

    private void saveTransaction() {
        try {
            ExpenseTransaction transaction = new ExpenseTransaction(
                0,
                LocalDate.parse(dateField.getText().trim()),
                "Thu tiền".equals(typeBox.getSelectedItem()) ? "income" : "expense",
                String.valueOf(categoryBox.getSelectedItem()),
                noteField.getText().trim(),
                new BigDecimal(amountField.getText().trim()),
                String.valueOf(walletBox.getSelectedItem())
            );
            database.createTransaction(transaction);
            clearForm();
            refresh();
        } catch (Exception error) {
            showError("Không lưu được giao dịch.\n" + error.getMessage());
        }
    }

    private void deleteSelected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            showError("Hãy chọn một dòng cần xóa.");
            return;
        }
        try {
            long id = ((Number) tableModel.getValueAt(row, 0)).longValue();
            database.deleteTransaction(id);
            refresh();
        } catch (Exception error) {
            showError("Không xóa được giao dịch.\n" + error.getMessage());
        }
    }

    private void clearForm() {
        dateField.setText(LocalDate.now().toString());
        typeBox.setSelectedItem("Chi tiền");
        categoryBox.setSelectedIndex(0);
        noteField.setText("");
        amountField.setText("");
        walletBox.setSelectedIndex(0);
    }

    private void refresh() {
        try {
            List<ExpenseTransaction> transactions = database.findAllTransactions();
            ExpenseSummary summary = FinanceAnalyzer.summarize(transactions);
            incomeValue.setText(moneyFormat.format(summary.income()));
            expenseValue.setText(moneyFormat.format(summary.expense()));
            balanceValue.setText(moneyFormat.format(summary.balance()));
            balanceValue.setForeground(summary.balance().compareTo(BigDecimal.ZERO) >= 0 ? PRIMARY : EXPENSE);

            tableModel.setRowCount(0);
            for (ExpenseTransaction transaction : transactions) {
                tableModel.addRow(new Object[] {
                    transaction.id(),
                    transaction.date(),
                    "income".equals(transaction.type()) ? "Thu tiền" : "Chi tiền",
                    transaction.category(),
                    transaction.note(),
                    moneyFormat.format(transaction.amount()),
                    transaction.wallet()
                });
            }
        } catch (Exception error) {
            showError("Không tải được dữ liệu.\n" + error.getMessage());
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(null, message, "Quản lí chi tiêu", JOptionPane.ERROR_MESSAGE);
    }

    private static final class TransactionTableRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            Component component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (isSelected) {
                component.setBackground(new Color(210, 229, 255));
            } else {
                component.setBackground(row % 2 == 0 ? Color.WHITE : new Color(247, 250, 253));
            }
            component.setForeground(TEXT);
            setBorder(new EmptyBorder(0, 10, 0, 10));
            setHorizontalAlignment(column == 0 || column == 5 ? SwingConstants.RIGHT : SwingConstants.LEFT);

            Object type = table.getModel().getValueAt(row, 2);
            if (column == 2 || column == 5) {
                if ("Thu tiền".equals(type)) {
                    component.setForeground(INCOME);
                } else if ("Chi tiền".equals(type)) {
                    component.setForeground(EXPENSE);
                }
            }
            return component;
        }
    }
}
