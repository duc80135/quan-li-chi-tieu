CREATE DATABASE IF NOT EXISTS expense_manager
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;

USE expense_manager;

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
);
