package com.monerosheild.service;

import com.monerosheild.algorithm.MoneyMuleGraphDetector;
import com.monerosheild.algorithm.TokenBucketRateLimiter;
import com.monerosheild.model.Account;
import com.monerosheild.model.RiskScoreResult;
import com.monerosheild.model.Transaction;
import com.monerosheild.repository.AccountRepository;
import com.monerosheild.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class TransactionService {

    public static class ProcessResult {
        public boolean success;
        public int httpStatusCode;
        public String txId;
        public String status;
        public String decision;
        public double riskScore;
        public String reason;
        public List<String> factors;
        public List<String> cyclePath;

        public ProcessResult(boolean success, int httpStatusCode, String txId, String status,
                             String decision, double riskScore, String reason, List<String> factors, List<String> cyclePath) {
            this.success = success;
            this.httpStatusCode = httpStatusCode;
            this.txId = txId;
            this.status = status;
            this.decision = decision;
            this.riskScore = riskScore;
            this.reason = reason;
            this.factors = factors;
            this.cyclePath = cyclePath;
        }
    }

    private final AccountRepository accountRepo;
    private final TransactionRepository txRepo;
    private final TokenBucketRateLimiter rateLimiter;
    private final MoneyMuleGraphDetector graphDetector;
    private final PythonBridgeClient pythonBridge;

    public TransactionService(AccountRepository accountRepo,
                              TransactionRepository txRepo,
                              TokenBucketRateLimiter rateLimiter,
                              MoneyMuleGraphDetector graphDetector,
                              PythonBridgeClient pythonBridge) {
        this.accountRepo = accountRepo;
        this.txRepo = txRepo;
        this.rateLimiter = rateLimiter;
        this.graphDetector = graphDetector;
        this.pythonBridge = pythonBridge;
    }

    public ProcessResult processTransaction(String senderId, String recipientId, BigDecimal amount, boolean simulateIpAnomaly) {
        String txId = "TX-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime now = LocalDateTime.now();

        // 1. Token Bucket Rate Limiter Check (Algorithm 1)
        if (!rateLimiter.tryAcquire(senderId)) {
            String reason = "RATE_LIMIT_EXCEEDED: Token bucket depleted for account " + senderId;
            txRepo.save(new Transaction(txId, senderId, recipientId, amount, "USD", now, "BLOCKED", 0.95, "REJECT_RATE_LIMIT", reason));
            txRepo.recordAudit(txId, "RATE_LIMIT_BURST", "WARNING", reason);

            return new ProcessResult(false, 429, txId, "BLOCKED", "REJECT_RATE_LIMIT", 0.95, reason, List.of("TOKEN_BUCKET_EXHAUSTED"), null);
        }

        // 2. Validate Accounts & Balance
        Account sender = accountRepo.findById(senderId);
        Account recipient = accountRepo.findById(recipientId);

        if (sender == null || recipient == null) {
            String reason = "INVALID_ACCOUNT: Sender or recipient does not exist";
            return new ProcessResult(false, 400, txId, "FAILED", "REJECT_INVALID_ACCOUNT", 0.0, reason, List.of(reason), null);
        }

        if (sender.getBalance().compareTo(amount) < 0) {
            String reason = "INSUFFICIENT_FUNDS: Available balance is $" + sender.getBalance();
            return new ProcessResult(false, 400, txId, "FAILED", "REJECT_INSUFFICIENT_FUNDS", 0.0, reason, List.of(reason), null);
        }

        // 3. Money Mule Laundering Ring Detection (Algorithm 2 - Graph Cycle Detection)
        MoneyMuleGraphDetector.CycleResult cycleCheck = graphDetector.checkHypotheticalCycle(senderId, recipientId);
        if (cycleCheck.isCycleDetected()) {
            String reason = "MONEY_MULE_RING_DETECTED: Circular fund movement cycle found [" + cycleCheck.getFormattedPath() + "]";
            txRepo.save(new Transaction(txId, senderId, recipientId, amount, "USD", now, "BLOCKED", 1.00, "REJECT_FRAUD", reason));
            txRepo.recordAudit(txId, "GRAPH_CYCLE_MONEY_MULE", "CRITICAL", reason);

            return new ProcessResult(false, 403, txId, "BLOCKED", "REJECT_FRAUD", 1.00, reason,
                    List.of("CIRCULAR_FLOW_CYCLE_DETECTED"), cycleCheck.getCyclePath());
        }

        // 4. Python AI Risk Model Evaluation (Python Microservice IPC)
        double baselineAvg = txRepo.getHistoricalAverage(senderId);
        int recentVelocity = txRepo.getRecentVelocity(senderId);

        RiskScoreResult riskResult = pythonBridge.evaluateRisk(
                senderId, recipientId, amount.doubleValue(),
                baselineAvg, recentVelocity, recipient.getAccountType(), simulateIpAnomaly
        );

        // 5. Final Decision Engine
        if (riskResult.getRiskScore() >= 0.70) {
            // High Risk Anomaly -> Block Transaction
            String reason = "AI_ANOMALY_BLOCKED: High anomaly score (" + riskResult.getRiskScore() + ") - " + String.join(", ", riskResult.getTriggeredFactors());
            txRepo.save(new Transaction(txId, senderId, recipientId, amount, "USD", now, "BLOCKED", riskResult.getRiskScore(), "REJECT_FRAUD", reason));
            txRepo.recordAudit(txId, "ML_OUTLIER_THRESHOLD", "CRITICAL", reason);

            return new ProcessResult(false, 403, txId, "BLOCKED", "REJECT_FRAUD", riskResult.getRiskScore(), reason, riskResult.getTriggeredFactors(), null);
        }

        // 6. Execute Atomic ACID SQL Fund Transfer
        boolean transferred = accountRepo.transferFunds(senderId, recipientId, amount);
        if (!transferred) {
            String reason = "TRANSACTION_ROLLBACK: Concurrency contention or balance update conflict";
            return new ProcessResult(false, 500, txId, "FAILED", "ROLLBACK", 0.0, reason, List.of(reason), null);
        }

        // 7. Success Settlement & Graph Topology Update
        String status = (riskResult.getRiskScore() >= 0.40) ? "FLAGGED" : "APPROVED";
        String decision = "SETTLED";
        String reason = status.equals("FLAGGED") ? "Settled with audit surveillance alert" : "Approved clean payment";

        txRepo.save(new Transaction(txId, senderId, recipientId, amount, "USD", now, status, riskResult.getRiskScore(), decision, reason));
        txRepo.updateGraphEdge(senderId, recipientId, amount);
        graphDetector.addEdge(senderId, recipientId);

        if (status.equals("FLAGGED")) {
            txRepo.recordAudit(txId, "ELEVATED_RISK_SURVEILLANCE", "WARNING", "Flagged payment settled under observation: " + String.join(", ", riskResult.getTriggeredFactors()));
        }

        return new ProcessResult(true, 200, txId, status, decision, riskResult.getRiskScore(), reason, riskResult.getTriggeredFactors(), null);
    }
}
