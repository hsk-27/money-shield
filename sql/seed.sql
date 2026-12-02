-- ============================================================================
-- MONERO-SHEILD SQL SEED DATA
-- ============================================================================

-- Clean existing data
DELETE FROM fraud_audit_ledger;
DELETE FROM graph_edges;
DELETE FROM transactions;
DELETE FROM merchants;
DELETE FROM accounts;

-- Insert Standard Accounts
INSERT INTO accounts (account_id, owner_name, account_type, balance, currency, risk_tier) VALUES
('ACC-1001', 'Alice Vance', 'PERSONAL', 14500.00, 'USD', 'LOW'),
('ACC-1002', 'Bob Martin', 'PERSONAL', 8200.50, 'USD', 'LOW'),
('ACC-1003', 'Apex Cloud Tech', 'MERCHANT', 95000.00, 'USD', 'LOW'),
('ACC-1004', 'Nexus Logistics', 'MERCHANT', 34200.00, 'USD', 'LOW'),
('ACC-1005', 'Diana Prince', 'PERSONAL', 6100.00, 'USD', 'MEDIUM');

-- Insert Suspicious Shell Accounts (For Money Mule Ring Simulation)
INSERT INTO accounts (account_id, owner_name, account_type, balance, currency, risk_tier) VALUES
('MULE-901', 'Vanguard Holding Alpha', 'SHELL_CORP', 12000.00, 'USD', 'HIGH'),
('MULE-902', 'Seashell Ventures Beta', 'SHELL_CORP', 11500.00, 'USD', 'HIGH'),
('MULE-903', 'Crestline Asset Gamma', 'SHELL_CORP', 10800.00, 'USD', 'HIGH');

-- Pre-seed some historic graph edges between standard accounts
INSERT INTO graph_edges (from_account, to_account, total_volume, tx_count) VALUES
('ACC-1001', 'ACC-1003', 120.00, 2),
('ACC-1002', 'ACC-1003', 45.00, 1),
('ACC-1005', 'ACC-1004', 350.00, 1);
