# ============================================================================
# MONEY-SHIELD PYTHON RISK ENGINE - STATISTICAL & BEHAVIORAL ANOMALY DETECTOR
# ============================================================================

import math
from typing import Dict, Any, List

class AnomalyDetector:
    """
    Lightweight, high-performance anomaly detection engine.
    Uses multi-variate statistical scoring (Z-score deviation, velocity bursts,
    IP distance risk, and high-risk recipient classification).
    """

    def __init__(self):
        # Default baseline values if historical sender data is scarce
        self.default_std_dev_ratio = 0.35  # std_dev ~ 35% of mean
        self.critical_zscore_threshold = 2.85
        self.warning_zscore_threshold = 1.95

    def evaluate(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        amount = float(payload.get("amount", 0.0))
        baseline_avg = float(payload.get("baseline_avg", 100.0))
        historical_amounts = payload.get("historical_amounts")
        recent_velocity = int(payload.get("recent_velocity", 0)) # transactions in last 5 min
        recipient_type = payload.get("recipient_type", "PERSONAL")
        ip_risk_flag = bool(payload.get("ip_risk_flag", False))

        factors: List[str] = []
        score_components = []

        # 1. Z-Score Amount Outlier Calculation
        valid_history = [float(x) for x in historical_amounts if float(x) > 0] if isinstance(historical_amounts, list) else []
        if valid_history:
            baseline_avg = sum(valid_history) / len(valid_history)

        if baseline_avg <= 0:
            baseline_avg = 100.0

        if len(valid_history) >= 2:
            variance = sum((x - baseline_avg) ** 2 for x in valid_history) / (len(valid_history) - 1)
            estimated_std_dev = max(math.sqrt(variance), 10.0)
        else:
            estimated_std_dev = max(baseline_avg * self.default_std_dev_ratio, 10.0)
        z_score = (amount - baseline_avg) / estimated_std_dev

        if z_score >= self.critical_zscore_threshold:
            factors.append(f"AMOUNT_CRITICAL_OUTLIER (Z-Score: {z_score:.2f})")
            score_components.append(0.55)
        elif z_score >= self.warning_zscore_threshold:
            factors.append(f"AMOUNT_ELEVATED_OUTLIER (Z-Score: {z_score:.2f})")
            score_components.append(0.30)
        else:
            score_components.append(0.05)

        # 2. Velocity Burst Check (Rapid-fire transactions)
        if recent_velocity >= 5:
            factors.append(f"VELOCITY_BURST_ATTACK ({recent_velocity} txs in 5m)")
            score_components.append(0.40)
        elif recent_velocity >= 3:
            factors.append(f"HIGH_FREQUENCY_TRAFFIC ({recent_velocity} txs in 5m)")
            score_components.append(0.20)
        else:
            score_components.append(0.02)

        # 3. Destination Entity Risk
        if recipient_type == "SHELL_CORP":
            factors.append("HIGH_RISK_SHELL_DESTINATION")
            score_components.append(0.35)
        elif recipient_type == "MERCHANT":
            score_components.append(0.03)

        # 4. Geolocation / IP Anomaly
        if ip_risk_flag:
            factors.append("UNRECOGNIZED_FOREIGN_IP_SIGNATURE")
            score_components.append(0.25)

        # Combine weighted non-linear risk score
        raw_score = sum(score_components)
        # Apply sigmoid-like normalization to bound between 0.00 and 1.00
        normalized_score = min(max(raw_score, 0.01), 0.99)

        # Determine Risk Level
        if normalized_score >= 0.70:
            risk_level = "CRITICAL"
            verdict = "BLOCK_RECOMMENDED"
        elif normalized_score >= 0.40:
            risk_level = "ELEVATED"
            verdict = "FLAG_FOR_REVIEW"
        else:
            risk_level = "LOW"
            verdict = "APPROVE"

        return {
            "risk_score": round(normalized_score, 4),
            "risk_level": risk_level,
            "verdict": verdict,
            "z_score": round(z_score, 2),
            "triggered_factors": factors if factors else ["NORMAL_TRANSACTION_PATTERN"],
            "model_confidence": 0.92
        }
