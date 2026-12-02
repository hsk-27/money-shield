# Money-Shield — Transaction & Fraud Risk Engine

Developed under the **VOIS for Tech (Vodafone Idea Foundation)** Data Science & Analytics track, **Money-Shield** is a transaction processing, exploratory analytics, and fraud risk engine built with a **Python** data science & anomaly-scoring layer, a **Java 23** backend, an embedded **ACID SQL** ledger (H2), Linux/Windows automation scripts, and a real-time web dashboard.

It combines exploratory data analysis, multi-variate statistical scoring, rate limiting, directed graph cycle detection, and double-entry SQL transactions to evaluate and audit payments in real time.

---

## Architecture

```
                         ┌─────────────────────────────────────────┐
                         │        Web Dashboard (HTML/JS)          │
                         │  Real-Time Graph & Attack Simulator UI  │
                         └────────────────────┬────────────────────┘
                                              │ HTTP/JSON (:8080)
                                              ▼
┌─────────────────────────────────────────────────────────────────────────────────────────────────┐
│                                     Java 23 Backend (:8080)                                     │
│                                                                                                 │
│  ┌──────────────────────────┐   ┌───────────────────────────┐   ┌────────────────────────────┐  │
│  │  TokenBucketRateLimiter  │   │  MoneyMuleGraphDetector   │   │     TransactionService     │  │
│  │  Burst & Velocity Guard  │──▶│  3-Color DFS Cycle Check  │──▶│  ACID Settlement & Audit   │  │
│  └──────────────────────────┘   └───────────────────────────┘   └───────┬────────────┬───────┘  │
└─────────────────────────────────────────────────────────────────────────┼────────────┼──────────┘
                                                                          │            │
                                                    HTTP/JSON (:5050)     │            │ JDBC (H2)
                                                                          ▼            ▼
                                       ┌──────────────────────────┐  ┌────────────────────────────┐
                                       │ Python Risk Microservice │  │    Embedded H2 Database    │
                                       │                          │  │                            │
                                       │ • Amount Z-Score         │  │ • accounts                 │
                                       │ • Velocity Burst Check   │  │ • merchants                │
                                       │ • Entity Classification  │  │ • transactions             │
                                       │ • IP Anomaly Flagging    │  │ • graph_edges              │
                                       └──────────────────────────┘  │ • fraud_audit_ledger       │
                                                                     └────────────────────────────┘
```

The Java HTTP server (`com.sun.net.httpserver.HttpServer`) uses **Java Virtual Threads** (`Executors.newVirtualThreadPerTaskExecutor()`) to handle concurrent requests without external servlet containers or heavy frameworks.

---

## Fraud Detection Pipeline

Every incoming `POST /api/transactions` request passes through three layers:

1. **Token Bucket Rate Limiter** (`com.moneyshield.algorithm.TokenBucketRateLimiter`)
   - Each sender account is assigned a token bucket with a capacity of `5.0` tokens and a refill rate of `1.5` tokens/sec.
   - Rapid bursts (e.g., automated card-testing or credential-stuffing traffic) exhaust the bucket and are rejected with `HTTP 429` (`REJECT_RATE_LIMIT`) before reaching the database.

2. **Money Mule Cycle Detection** (`com.moneyshield.algorithm.MoneyMuleGraphDetector`)
   - Models account-to-account transfers as a directed graph $G = (V, E)$.
   - Runs a **3-color Depth-First Search** (`WHITE`, `GRAY`, `BLACK`) to detect directed back-edges before committing a transfer.
   - If adding `(sender, recipient)` forms a cycle (e.g., `A -> B -> C -> A`), the engine reconstructs the ring path and blocks the transaction with `HTTP 403` (`REJECT_FRAUD`).
   - **Complexity**: $O(V + E)$ time, $O(V)$ space.

3. **Statistical Anomaly Microservice** (`python-risk-engine/anomaly_detector.py`)
   - Evaluates transaction features over HTTP (`POST /api/score` on port `5050`):
     - **Amount Z-Score**: $Z = \frac{\text{amount} - \mu_{\text{baseline}}}{\sigma_{\text{est}}}$ computed from historical transaction samples when provided (`historical_amounts`) or the sender's baseline average.
     - **Velocity Bursts**: Flags accounts with high transaction counts in the last 5 minutes.
     - **Destination Risk**: Applies elevated weighting for `SHELL_CORP` destinations.
     - **IP Anomaly**: Flags unrecognized foreign IP signatures.
   - Outputs a normalized risk score in `[0.01, 0.99]`, a risk level (`LOW`, `ELEVATED`, `CRITICAL`), triggered factors, and a verdict (`APPROVE`, `FLAG_FOR_REVIEW`, `BLOCK_RECOMMENDED`).

---

## Data Science & Exploratory Analytics (`analytics/`)

[`analytics/transaction_eda.py`](analytics/transaction_eda.py) and [`analytics/fraud_eda_notebook.ipynb`](analytics/fraud_eda_notebook.ipynb) provide a reproducible Pandas, NumPy, Matplotlib/Seaborn, and Scikit-Learn workflow matching the SQL schema:

- **Exploratory Data Analysis**: Summarizes transaction counts, mean/median/95th-percentile amounts, and fraud prevalence across `MERCHANT`, `PERSONAL`, and `SHELL_CORP` accounts, and exports distribution plots via `--save-plots`.
- **Holdout Model Benchmarking (25% Stratified Split, `n=1200`)**:

| Model / Scorer | Accuracy | Precision | Recall | F1-Score | ROC-AUC |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `AnomalyDetector` (`threshold >= 0.40`) | 0.9533 | 0.8286 | 0.9667 | 0.8923 | 0.9955 |
| `LogisticRegression` (baseline) | 0.9833 | 1.0000 | 0.9167 | 0.9565 | 0.9990 |
| `IsolationForest` (unsupervised) | 0.9367 | 0.8727 | 0.8000 | 0.8348 | 0.9892 |

---

## Database Schema & SQL Analytics

The schema in [`sql/schema.sql`](sql/schema.sql) is compatible with H2 2.2+ (PostgreSQL mode) and standard ANSI SQL:

- `accounts` — Account metadata, type (`PERSONAL`, `MERCHANT`, `SHELL_CORP`), balance (`CHECK (balance >= 0)`), and risk tier.
- `merchants` — Merchant registry with MCC codes and risk factors.
- `transactions` — Transaction ledger storing status (`APPROVED`, `BLOCKED`, `FLAGGED`), risk score, decision, and flag reasons.
- `graph_edges` — Aggregated directed money flows (`from_account`, `to_account`, `total_volume`, `tx_count`).
- `fraud_audit_ledger` — Immutable compliance log recording rule codes, severities, and anomaly details.

[`sql/analytics_queries.sql`](sql/analytics_queries.sql) includes analytical queries using SQL window functions (rolling 5-transaction averages per sender) and CTEs (inflow-to-outflow ratio analysis for pass-through accounts).

---

## API Endpoints

### Java Backend (`http://localhost:8080`)

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/` | Serves the interactive web dashboard (`dashboard/index.html`) |
| `GET` | `/api/status` | Engine status, Java version, and active graph node count |
| `GET` | `/api/accounts` | List all accounts and current balances |
| `GET` | `/api/transactions` | Fetch the 25 most recent transactions |
| `POST` | `/api/transactions` | Submit a transaction for rate-limit, graph, and anomaly evaluation |
| `GET` | `/api/graph` | Retrieve the current directed money-flow graph |
| `GET` | `/api/audit` | Retrieve recent entries from `fraud_audit_ledger` |
| `POST` | `/api/reset` | Reset database state and re-seed initial data |

### Python Risk Engine (`http://localhost:5050`)

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/health` | Service health check |
| `POST` | `/api/score` | Compute statistical anomaly score and verdict for a transaction payload |

---

## Project Structure

```
money-shield/
├── analytics/
│   ├── fraud_eda_notebook.ipynb    # Interactive EDA, plots & model comparison notebook
│   ├── requirements.txt            # Data science stack (pandas, numpy, scikit-learn, seaborn)
│   └── transaction_eda.py          # Reproducible EDA & holdout benchmarking script
├── dashboard/
│   └── index.html                  # Real-time monitoring & attack simulation UI
├── java-backend/
│   ├── pom.xml                     # Maven config (Java 23, H2 2.2.224, org.json)
│   └── src/main/java/com/moneyshield/
│       ├── MoneyShieldApplication.java   # Server entry point & Virtual Thread executor
│       ├── algorithm/              # TokenBucketRateLimiter, MoneyMuleGraphDetector
│       ├── controller/             # TransactionController (HTTP routing & static UI)
│       ├── model/                  # Account, Transaction, RiskScoreResult
│       ├── repository/             # DatabaseConnection, AccountRepository, TransactionRepository
│       └── service/                # TransactionService, PythonBridgeClient
├── python-risk-engine/
│   ├── engine.py                   # Standard-library HTTP microservice (:5050)
│   ├── anomaly_detector.py         # Multi-variate statistical scoring logic
│   └── test_inference.py           # Unit tests for AnomalyDetector
├── sql/
│   ├── schema.sql                  # Relational schema & indexes
│   ├── seed.sql                    # Initial accounts, merchants, and baseline data
│   └── analytics_queries.sql       # Window function & CTE fraud analytics queries
├── run.sh                          # Linux / macOS 1-click launcher
├── run.ps1                         # PowerShell 1-click launcher
├── run.bat                         # Windows Batch 1-click launcher
└── LICENSE                         # MIT License
```

---

## Getting Started

### Prerequisites

- **Java 23** (JDK 23+)
- **Apache Maven 3.9+**
- **Python 3.9+** (uses standard library only — no `pip install` required)

### Quick Start (Linux / macOS)

```bash
chmod +x run.sh
./run.sh
```

### Quick Start (Windows)

Run via PowerShell:

```powershell
.\run.ps1
```

Or double-click `run.bat`. All launchers start the Python risk microservice on port `5050`, compile and start the Java backend on port `8080`, and serve the dashboard at `http://localhost:8080`.

### Manual Start (Cross-Platform)

1. **Start the Python Risk Microservice**:
   ```bash
   cd python-risk-engine
   python engine.py
   ```

2. **Start the Java Backend** (in a separate terminal):
   ```bash
   cd java-backend
   mvn compile exec:java -Dexec.mainClass="com.moneyshield.MoneyShieldApplication"
   ```

3. Open `http://localhost:8080` in your browser.

---

## Running Tests & Analytics

Run the Python anomaly detector unit tests:

```bash
python python-risk-engine/test_inference.py
```

Run the exploratory data analysis and model benchmark pipeline (requires `analytics/requirements.txt`):

```bash
pip install -r analytics/requirements.txt
python analytics/transaction_eda.py --save-plots
```

---

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
