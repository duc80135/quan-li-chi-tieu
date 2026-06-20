# App quản lí chi tiêu Java kết nối Laragon MySQL

Đây là ứng dụng web demo quản lí chi tiêu cá nhân viết bằng Java. Backend dùng HTTP server tích hợp trong JDK và lưu dữ liệu vào MySQL của Laragon.

## Chức năng

- Nhập tiền lương, thưởng, thu nhập khác.
- Nhập khoản chi theo ngày, danh mục, ghi chú, số tiền và ví.
- Lưu, đọc và xóa giao dịch từ MySQL database.
- Tính tổng thu, tổng chi, số dư và tỉ lệ tiết kiệm.
- Phân bổ khoản chi theo danh mục.
- Đưa ra lời khuyên tài chính thay đổi theo số tiền thật trong chương trình.

## Công nghệ

- Java 17 trở lên.
- Laragon MySQL 8.x.
- Maven 3.9 trở lên.
- MySQL Connector/J qua Maven.
- HTML, CSS, JavaScript thuần.

## Cấu trúc code Java

- `ExpenseManagerApplication.java`: khởi động server, khai báo route API và chứa giao diện HTML.
- `ExpenseDatabase.java`: kết nối Laragon MySQL, tạo database/bảng, thêm/xóa/đọc giao dịch.
- `ExpenseTransaction.java`: model dữ liệu của một giao dịch thu/chi.
- `ExpenseSummary.java`: model dữ liệu thống kê tổng thu, tổng chi, số dư và danh mục.
- `TransactionRequest.java`: đọc JSON từ form, kiểm tra dữ liệu nhập và lấy id khi xóa.
- `FinanceAnalyzer.java`: tính thống kê và tạo lời khuyên tài chính.
- `JsonUtil.java`: parse JSON đơn giản và escape dữ liệu trả về frontend.
- `HttpResponses.java`: gửi HTTP response chung cho các API.

## Database Laragon

Thông tin kết nối mặc định:

```text
Host: localhost
Port: 3306
User: root
Password: để trống
Database: expense_manager
```

App sẽ tự tạo database `expense_manager` và bảng `transactions` nếu chưa có.

## Cách chạy

1. Mở Laragon.
2. Bấm `Start All` để bật MySQL.
3. Chạy app:

### Chạy app desktop Java Swing

```powershell
powershell -ExecutionPolicy Bypass -File .\start-desktop.ps1
```

Hoặc chạy trực tiếp bằng Maven:

```powershell
mvn compile exec:java
```

### Chạy bằng Maven

```powershell
mvn compile exec:java
```

Nếu terminal hiện tại chưa nhận lệnh `mvn`, mở PowerShell mới hoặc chạy:

```powershell
& "$env:LOCALAPPDATA\Programs\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd" compile exec:java
```

### Chạy bằng script

```powershell
powershell -ExecutionPolicy Bypass -File .\start-app.ps1
```

Hoặc chạy trong terminal hiện tại:

```powershell
powershell -ExecutionPolicy Bypass -File .\run.ps1
```

4. Mở trình duyệt:

```text
http://localhost:8080
```

## Kiểm tra database bằng mysql.exe

```powershell
& "C:\laragon\bin\mysql\mysql-8.4.3-winx64\bin\mysql.exe" -uroot -e "USE expense_manager; SELECT * FROM transactions;"
```
