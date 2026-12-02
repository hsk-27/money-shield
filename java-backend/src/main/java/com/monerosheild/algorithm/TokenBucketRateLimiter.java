package com.monerosheild.algorithm;

import java.util.concurrent.ConcurrentHashMap;

/**
 * High-Throughput Sliding Token Bucket Rate Limiter.
 * Prevents rapid velocity attacks, DDoS, and automated card-testing scripts.
 */
public class TokenBucketRateLimiter {

    private static class Bucket {
        private final double capacity;
        private final double refillTokensPerSecond;
        private double availableTokens;
        private long lastRefillTimestampMs;

        public Bucket(double capacity, double refillTokensPerSecond) {
            this.capacity = capacity;
            this.refillTokensPerSecond = refillTokensPerSecond;
            this.availableTokens = capacity;
            this.lastRefillTimestampMs = System.currentTimeMillis();
        }

        public synchronized boolean tryConsume(int tokens) {
            refill();
            if (availableTokens >= tokens) {
                availableTokens -= tokens;
                return true;
            }
            return false;
        }

        public synchronized double getAvailableTokens() {
            refill();
            return availableTokens;
        }

        private void refill() {
            long now = System.currentTimeMillis();
            double elapsedSeconds = (now - lastRefillTimestampMs) / 1000.0;
            if (elapsedSeconds > 0) {
                double tokensToAdd = elapsedSeconds * refillTokensPerSecond;
                availableTokens = Math.min(capacity, availableTokens + tokensToAdd);
                lastRefillTimestampMs = now;
            }
        }
    }

    private final ConcurrentHashMap<String, Bucket> accountBuckets = new ConcurrentHashMap<>();
    private final double defaultCapacity;
    private final double defaultRefillRate;

    public TokenBucketRateLimiter(double defaultCapacity, double defaultRefillRate) {
        this.defaultCapacity = defaultCapacity;
        this.defaultRefillRate = defaultRefillRate;
    }

    /**
     * Attempts to acquire 1 transaction token for the specified account.
     * @param accountId Sender account ID
     * @return true if permitted, false if rate limited
     */
    public boolean tryAcquire(String accountId) {
        Bucket bucket = accountBuckets.computeIfAbsent(
                accountId,
                k -> new Bucket(defaultCapacity, defaultRefillRate)
        );
        return bucket.tryConsume(1);
    }

    public double getRemainingTokens(String accountId) {
        Bucket bucket = accountBuckets.get(accountId);
        return bucket != null ? bucket.getAvailableTokens() : defaultCapacity;
    }

    public void reset(String accountId) {
        accountBuckets.remove(accountId);
    }

    public void resetAll() {
        accountBuckets.clear();
    }
}
