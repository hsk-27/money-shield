-- ============================================================================
-- MONERO-SHEILD ADVANCED ANALYTICAL SQL QUERIES
-- High-signal SQL queries demonstrating window functions, CTEs & risk aggregates
-- ============================================================================

-- 1. Rolling Moving Average & Outlier Spike Detection per Account (Window Function)
-- Flags transactions where the amount is > 300% of the sender's 5-transaction rolling average
SELECT 
    tx_id,
    sender_id,
    amount,
    timestamp,
    AVG(amount) OVER (
        PARTITION BY sender_id 
        ORDER BY timestamp 
        ROWS BETWEEN 5 PRECEDING AND 1 PRECEDING
    ) AS rolling_avg_prev_5,
    CASE 
        WHEN amount > 3.0 * AVG(amount) OVER (
            PARTITION BY sender_id 
            ORDER BY timestamp 
            ROWS BETWEEN 5 PRECEDING AND 1 PRECEDING
        ) THEN 'ANOMALOUS_VELOCITY_SPIKE'
        ELSE 'NORMAL'
    END AS statistical_flag
FROM transactions
ORDER BY timestamp DESC;

-- 2. Money Mule In-Degree / Out-Degree Ratio Analysis (Common Table Expression CTE)
-- Detects rapid pass-through shell accounts where inflows closely match immediate outflows
WITH AccountFlows AS (
    SELECT 
        from_account AS account_id,
        SUM(total_volume) AS total_outflow,
        SUM(tx_count) AS out_degree
    FROM graph_edges
    GROUP BY from_account
),
AccountInflows AS (
    SELECT 
        to_account AS account_id,
        SUM(total_volume) AS total_inflow,
        SUM(tx_count) AS in_degree
    FROM graph_edges
    GROUP BY to_account
)
SELECT 
    a.account_id,
    a.owner_name,
    a.account_type,
    COALESCE(i.total_inflow, 0) AS total_inflow,
    COALESCE(o.total_outflow, 0) AS total_outflow,
    COALESCE(i.in_degree, 0) AS in_count,
    COALESCE(o.out_degree, 0) AS out_count,
    CASE 
        WHEN COALESCE(i.total_inflow, 0) > 0 AND 
             ABS(COALESCE(i.total_inflow, 0) - COALESCE(o.total_outflow, 0)) / COALESCE(i.total_inflow, 0) < 0.15 
             AND a.account_type = 'SHELL_CORP' THEN 'HIGH_PROBABILITY_MONEY_MULE'
        ELSE 'STANDARD'
    END AS mule_risk_verdict
FROM accounts a
LEFT JOIN AccountFlows o ON a.account_id = o.account_id
LEFT JOIN AccountInflows i ON a.account_id = i.account_id
WHERE COALESCE(i.in_degree, 0) > 0 OR COALESCE(o.out_degree, 0) > 0;

-- 3. Top 10 Fraud Rules Triggered & Audit Severity Breakdown
SELECT 
    rule_code,
    severity,
    COUNT(*) AS trigger_count,
    MAX(recorded_at) AS last_triggered
FROM fraud_audit_ledger
GROUP BY rule_code, severity
ORDER BY trigger_count DESC;
