# Laragon MySQL database

App hiện dùng MySQL trong Laragon.

## Kết nối

```text
Host: localhost
Port: 3306
User: root
Password: để trống
Database: expense_manager
```

## Driver Java

File driver:

```text
lib/mysql-connector-j-9.7.0.jar
```

Chuỗi kết nối Java:

```java
jdbc:mysql://localhost:3306/expense_manager?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh
```

## Schema

Xem file:

```text
db/schema.sql
```
