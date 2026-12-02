package com.monerosheild.repository;

import com.monerosheild.model.Account;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class AccountRepository {

    public Account findById(String accountId) {
        String sql = "SELECT account_id, owner_name, account_type, balance, currency, risk_tier FROM accounts WHERE account_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Account(
                            rs.getString("account_id"),
                            rs.getString("owner_name"),
                            rs.getString("account_type"),
                            rs.getBigDecimal("balance"),
                            rs.getString("currency"),
                            rs.getString("risk_tier")
                    );
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public List<Account> findAll() {
        List<Account> accounts = new ArrayList<>();
        String sql = "SELECT account_id, owner_name, account_type, balance, currency, risk_tier FROM accounts ORDER BY account_id";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                accounts.add(new Account(
                        rs.getString("account_id"),
                        rs.getString("owner_name"),
                        rs.getString("account_type"),
                        rs.getBigDecimal("balance"),
                        rs.getString("currency"),
                        rs.getString("risk_tier")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return accounts;
    }

    public boolean transferFunds(String senderId, String recipientId, BigDecimal amount) {
        String debitSql = "UPDATE accounts SET balance = balance - ? WHERE account_id = ? AND balance >= ?";
        String creditSql = "UPDATE accounts SET balance = balance + ? WHERE account_id = ?";

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false); // ACID Transaction Block
            try (PreparedStatement psDebit = conn.prepareStatement(debitSql);
                 PreparedStatement psCredit = conn.prepareStatement(creditSql)) {

                // 1. Debit Sender
                psDebit.setBigDecimal(1, amount);
                psDebit.setString(2, senderId);
                psDebit.setBigDecimal(3, amount);
                int debitCount = psDebit.executeUpdate();
                if (debitCount == 0) {
                    conn.rollback();
                    return false; // Insufficient funds
                }

                // 2. Credit Recipient
                psCredit.setBigDecimal(1, amount);
                psCredit.setString(2, recipientId);
                psCredit.executeUpdate();

                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
