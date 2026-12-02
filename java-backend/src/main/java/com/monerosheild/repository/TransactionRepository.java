package com.monerosheild.repository;

import com.monerosheild.model.Transaction;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class TransactionRepository {

    public void save(Transaction tx) {
        String sql = "INSERT INTO transactions (tx_id, sender_id, recipient_id, amount, currency, timestamp, status, risk_score, decision, flag_reason) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tx.getTxId());
            ps.setString(2, tx.getSenderId());
            ps.setString(3, tx.getRecipientId());
            ps.setBigDecimal(4, tx.getAmount());
            ps.setString(5, tx.getCurrency());
            ps.setTimestamp(6, Timestamp.valueOf(tx.getTimestamp()));
            ps.setString(7, tx.getStatus());
            ps.setDouble(8, tx.getRiskScore());
            ps.setString(9, tx.getDecision());
            ps.setString(10, tx.getFlagReason());
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void recordAudit(String txId, String ruleCode, String severity, String details) {
        String sql = "INSERT INTO fraud_audit_ledger (tx_id, rule_code, severity, anomaly_details) VALUES (?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, txId);
            ps.setString(2, ruleCode);
            ps.setString(3, severity);
            ps.setString(4, details);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void updateGraphEdge(String fromAccount, String toAccount, BigDecimal amount) {
        String updateSql = "UPDATE graph_edges SET total_volume = total_volume + ?, tx_count = tx_count + 1, last_updated = CURRENT_TIMESTAMP WHERE from_account = ? AND to_account = ?";
        String insertSql = "INSERT INTO graph_edges (from_account, to_account, total_volume, tx_count, last_updated) VALUES (?, ?, ?, 1, CURRENT_TIMESTAMP)";

        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setBigDecimal(1, amount);
                psUpdate.setString(2, fromAccount);
                psUpdate.setString(3, toAccount);
                int rows = psUpdate.executeUpdate();
                if (rows == 0) {
                    try (PreparedStatement psInsert = conn.prepareStatement(insertSql)) {
                        psInsert.setString(1, fromAccount);
                        psInsert.setString(2, toAccount);
                        psInsert.setBigDecimal(3, amount);
                        psInsert.executeUpdate();
                    }
                }
            }
        } catch (SQLException e) {
            // Non-critical graph statistic fallback
        }
    }

    /**
     * Advanced SQL Window Query:
     * Computes sender's historical average transaction amount.
     */
    public double getHistoricalAverage(String senderId) {
        String sql = "SELECT AVG(amount) FROM transactions WHERE sender_id = ? AND status = 'APPROVED'";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, senderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    double val = rs.getDouble(1);
                    return val > 0 ? val : 100.0;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 100.0;
    }

    /**
     * Velocity check: counts transactions from sender in last 5 minutes.
     */
    public int getRecentVelocity(String senderId) {
        String sql = "SELECT COUNT(*) FROM transactions WHERE sender_id = ? AND timestamp >= DATEADD('MINUTE', -5, CURRENT_TIMESTAMP)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, senderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public List<Transaction> findRecent(int limit) {
        List<Transaction> list = new ArrayList<>();
        String sql = "SELECT tx_id, sender_id, recipient_id, amount, currency, timestamp, status, risk_score, decision, flag_reason " +
                     "FROM transactions ORDER BY timestamp DESC LIMIT ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Transaction(
                            rs.getString("tx_id"),
                            rs.getString("sender_id"),
                            rs.getString("recipient_id"),
                            rs.getBigDecimal("amount"),
                            rs.getString("currency"),
                            rs.getTimestamp("timestamp").toLocalDateTime(),
                            rs.getString("status"),
                            rs.getDouble("risk_score"),
                            rs.getString("decision"),
                            rs.getString("flag_reason")
                    ));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }
}
