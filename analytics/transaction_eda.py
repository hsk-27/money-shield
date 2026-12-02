"""
Exploratory Data Analysis (EDA) and Fraud Model Benchmarking for Money-Shield.

Generates a reproducible synthetic transaction ledger matching the SQL schema,
performs Pandas feature/distribution analysis, evaluates the statistical
AnomalyDetector microservice logic, and benchmarks against scikit-learn models.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path
from typing import Dict, Any

import numpy as np
import pandas as pd
from sklearn.ensemble import IsolationForest
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    accuracy_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler

PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "python-risk-engine"))

from anomaly_detector import AnomalyDetector  # noqa: E402


def generate_transaction_dataset(n_samples: int = 1200, seed: int = 42) -> pd.DataFrame:
    """Create a reproducible synthetic ledger mirroring Money-Shield account profiles."""
    rng = np.random.default_rng(seed)

    n_legit = int(n_samples * 0.80)
    n_fraud = n_samples - n_legit

    # Legitimate transaction cohort (includes occasional high-spend outliers)
    legit_baseline = rng.uniform(35.0, 450.0, size=n_legit)
    legit_scale = np.where(
        rng.random(n_legit) < 0.04,
        rng.uniform(2.0, 3.3, size=n_legit),
        rng.normal(1.0, 0.25, size=n_legit),
    )
    legit_amount = np.clip(legit_baseline * legit_scale, 5.0, None)
    legit_velocity = rng.choice([0, 1, 2, 3, 4], size=n_legit, p=[0.58, 0.24, 0.12, 0.04, 0.02])
    legit_types = rng.choice(
        ["PERSONAL", "MERCHANT", "SHELL_CORP"], size=n_legit, p=[0.47, 0.50, 0.03]
    )
    legit_ip = rng.choice([False, True], size=n_legit, p=[0.94, 0.06])

    # Fraudulent cohort (mix of amount spikes, stealthy velocity bursts, shell layering, IP mismatch)
    fraud_baseline = rng.uniform(40.0, 350.0, size=n_fraud)
    spike_multiplier = np.where(
        rng.random(n_fraud) < 0.28,
        rng.uniform(1.3, 2.5, size=n_fraud),
        rng.uniform(2.6, 16.0, size=n_fraud),
    )
    fraud_amount = fraud_baseline * spike_multiplier
    fraud_velocity = rng.choice(
        [1, 2, 3, 4, 5, 6, 7], size=n_fraud, p=[0.10, 0.12, 0.18, 0.16, 0.20, 0.14, 0.10]
    )
    fraud_types = rng.choice(
        ["PERSONAL", "MERCHANT", "SHELL_CORP"], size=n_fraud, p=[0.28, 0.17, 0.55]
    )
    fraud_ip = rng.choice([False, True], size=n_fraud, p=[0.32, 0.68])

    df = pd.DataFrame(
        {
            "baseline_avg": np.concatenate([legit_baseline, fraud_baseline]).round(2),
            "amount": np.concatenate([legit_amount, fraud_amount]).round(2),
            "recent_velocity": np.concatenate([legit_velocity, fraud_velocity]),
            "recipient_type": np.concatenate([legit_types, fraud_types]),
            "ip_risk_flag": np.concatenate([legit_ip, fraud_ip]),
            "is_fraud": np.concatenate(
                [np.zeros(n_legit, dtype=int), np.ones(n_fraud, dtype=int)]
            ),
        }
    )

    df = df.sample(frac=1.0, random_state=seed).reset_index(drop=True)
    df.insert(0, "tx_id", [f"TX-{idx:05d}" for idx in range(1, len(df) + 1)])
    df["amount_ratio"] = (df["amount"] / df["baseline_avg"]).round(3)
    return df


def score_with_detector(df: pd.DataFrame) -> pd.DataFrame:
    """Run every transaction through the production AnomalyDetector."""
    detector = AnomalyDetector()
    results = [
        detector.evaluate(
            {
                "amount": row.amount,
                "baseline_avg": row.baseline_avg,
                "recent_velocity": int(row.recent_velocity),
                "recipient_type": row.recipient_type,
                "ip_risk_flag": bool(row.ip_risk_flag),
            }
        )
        for row in df.itertuples(index=False)
    ]

    scored = df.copy()
    scored["risk_score"] = [r["risk_score"] for r in results]
    scored["risk_level"] = [r["risk_level"] for r in results]
    scored["verdict"] = [r["verdict"] for r in results]
    scored["z_score"] = [r["z_score"] for r in results]
    return scored


def compute_metrics(y_true: np.ndarray, y_pred: np.ndarray, y_prob: np.ndarray) -> Dict[str, Any]:
    """Return classification metrics and confusion matrix counts."""
    cm = confusion_matrix(y_true, y_pred)
    return {
        "accuracy": round(float(accuracy_score(y_true, y_pred)), 4),
        "precision": round(float(precision_score(y_true, y_pred, zero_division=0)), 4),
        "recall": round(float(recall_score(y_true, y_pred, zero_division=0)), 4),
        "f1": round(float(f1_score(y_true, y_pred, zero_division=0)), 4),
        "roc_auc": round(float(roc_auc_score(y_true, y_prob)), 4),
        "confusion_matrix": cm.tolist(),
    }


def benchmark_models(scored_df: pd.DataFrame, seed: int = 42) -> Dict[str, Dict[str, Any]]:
    """Compare AnomalyDetector against LogisticRegression and IsolationForest."""
    features = pd.DataFrame(
        {
            "amount_ratio": scored_df["amount_ratio"],
            "z_score": scored_df["z_score"],
            "recent_velocity": scored_df["recent_velocity"],
            "is_shell": (scored_df["recipient_type"] == "SHELL_CORP").astype(int),
            "ip_risk_flag": scored_df["ip_risk_flag"].astype(int),
        }
    )
    y = scored_df["is_fraud"].to_numpy()

    X_train, X_test, y_train, y_test, idx_train, idx_test = train_test_split(
        features, y, scored_df.index.to_numpy(), test_size=0.25, stratify=y, random_state=seed
    )

    scaler = StandardScaler()
    X_train_scaled = scaler.fit_transform(X_train)
    X_test_scaled = scaler.transform(X_test)

    # 1. AnomalyDetector (flag threshold >= 0.40)
    det_scores = scored_df.loc[idx_test, "risk_score"].to_numpy()
    det_preds = (det_scores >= 0.40).astype(int)

    # 2. Logistic Regression baseline
    lr = LogisticRegression(max_iter=1000, random_state=seed)
    lr.fit(X_train_scaled, y_train)
    lr_probs = lr.predict_proba(X_test_scaled)[:, 1]
    lr_preds = (lr_probs >= 0.50).astype(int)

    # 3. Unsupervised Isolation Forest baseline
    contamination = float(np.mean(y_train))
    iso = IsolationForest(contamination=contamination, random_state=seed)
    iso.fit(X_train_scaled)
    iso_raw = -iso.score_samples(X_test_scaled)
    iso_preds = (iso.predict(X_test_scaled) == -1).astype(int)

    return {
        "AnomalyDetector (threshold>=0.40)": compute_metrics(y_test, det_preds, det_scores),
        "LogisticRegression": compute_metrics(y_test, lr_preds, lr_probs),
        "IsolationForest": compute_metrics(y_test, iso_preds, iso_raw),
    }


def save_eda_plots(scored_df: pd.DataFrame, output_dir: Path) -> None:
    """Generate EDA and risk score distribution visualizations."""
    import matplotlib

    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    import seaborn as sns

    output_dir.mkdir(parents=True, exist_ok=True)
    sns.set_theme(style="darkgrid")

    fig, axes = plt.subplots(1, 2, figsize=(12, 4.5))
    sns.histplot(
        data=scored_df,
        x="risk_score",
        hue="is_fraud",
        bins=20,
        kde=True,
        ax=axes[0],
        palette={0: "#10b981", 1: "#ef4444"},
    )
    axes[0].set_title("AnomalyDetector Risk Score Distribution")
    axes[0].set_xlabel("Normalized Risk Score")

    fraud_rates = (
        scored_df.groupby("recipient_type")["is_fraud"].mean().mul(100).reset_index()
    )
    sns.barplot(data=fraud_rates, x="recipient_type", y="is_fraud", ax=axes[1], color="#6366f1")
    axes[1].set_title("Observed Fraud Rate by Recipient Entity Type")
    axes[1].set_ylabel("Fraud Rate (%)")
    axes[1].set_xlabel("Recipient Account Type")

    plt.tight_layout()
    fig.savefig(output_dir / "eda_risk_overview.png", dpi=150)
    plt.close(fig)


def run_pipeline(save_plots: bool = False) -> Dict[str, Any]:
    """Execute full EDA and model benchmarking workflow."""
    df = generate_transaction_dataset()
    scored_df = score_with_detector(df)

    eda_by_type = (
        scored_df.groupby("recipient_type")
        .agg(
            tx_count=("tx_id", "count"),
            mean_amount=("amount", "mean"),
            median_amount=("amount", "median"),
            p95_amount=("amount", lambda s: float(np.percentile(s, 95))),
            fraud_rate=("is_fraud", "mean"),
        )
        .round(4)
    )

    benchmarks = benchmark_models(scored_df)

    if save_plots:
        save_eda_plots(scored_df, PROJECT_ROOT / "analytics" / "output")

    return {
        "rows": len(scored_df),
        "fraud_prevalence": round(float(scored_df["is_fraud"].mean()), 4),
        "eda_by_type": eda_by_type,
        "benchmarks": benchmarks,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="Money-Shield Transaction EDA & Benchmarks")
    parser.add_argument("--save-plots", action="store_true", help="Export EDA charts to analytics/output/")
    args = parser.parse_args()

    summary = run_pipeline(save_plots=args.save_plots)
    print("=== Money-Shield Transaction Dataset Summary ===")
    print(f"Transactions: {summary['rows']} | Fraud Prevalence: {summary['fraud_prevalence']:.2%}\n")
    print("=== EDA by Recipient Account Type ===")
    print(summary["eda_by_type"].to_string())
    print("\n=== Holdout Evaluation (25% Stratified Split) ===")
    for name, metrics in summary["benchmarks"].items():
        print(
            f"{name:34s} | Acc={metrics['accuracy']:.4f} "
            f"Prec={metrics['precision']:.4f} Rec={metrics['recall']:.4f} "
            f"F1={metrics['f1']:.4f} AUC={metrics['roc_auc']:.4f} "
            f"CM={metrics['confusion_matrix']}"
        )


if __name__ == "__main__":
    main()
