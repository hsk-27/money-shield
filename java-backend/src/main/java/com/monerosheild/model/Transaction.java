package com.monerosheild.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Transaction {
    private String txId;
    private String senderId;
    private String recipientId;
    private BigDecimal amount;
    private String currency;
    private LocalDateTime timestamp;
    private String status; // APPROVED, BLOCKED, FLAGGED
    private double riskScore;
    private String decision;
    private String flagReason;

    public Transaction(String txId, String senderId, String recipientId, BigDecimal amount,
                       String currency, LocalDateTime timestamp, String status,
                       double riskScore, String decision, String flagReason) {
        this.txId = txId;
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.amount = amount;
        this.currency = currency;
        this.timestamp = timestamp;
        this.status = status;
        this.riskScore = riskScore;
        this.decision = decision;
        this.flagReason = flagReason;
    }

    public String getTxId() { return txId; }
    public String getSenderId() { return senderId; }
    public String getRecipientId() { return recipientId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public String getStatus() { return status; }
    public double getRiskScore() { return riskScore; }
    public String getDecision() { return decision; }
    public String getFlagReason() { return flagReason; }
}
