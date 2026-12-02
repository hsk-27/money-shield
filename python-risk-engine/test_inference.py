# ============================================================================
# MONEY-SHIELD PYTHON ENGINE TEST SUITE
# ============================================================================

from anomaly_detector import AnomalyDetector

def run_tests():
    detector = AnomalyDetector()
    print("Testing Python Risk Model...")

    # Case 1: Normal coffee / cloud service payment
    normal_payload = {
        "amount": 45.00,
        "baseline_avg": 50.00,
        "recent_velocity": 0,
        "recipient_type": "MERCHANT",
        "ip_risk_flag": False
    }
    res1 = detector.evaluate(normal_payload)
    print("Test 1 (Legitimate):", res1)
    assert res1["risk_level"] == "LOW", f"Expected LOW, got {res1['risk_level']}"
    assert res1["risk_score"] < 0.20, f"Expected < 0.20, got {res1['risk_score']}"

    # Case 2: Outlier velocity burst & high amount
    attack_payload = {
        "amount": 25000.00,
        "baseline_avg": 200.00,
        "recent_velocity": 6,
        "recipient_type": "SHELL_CORP",
        "ip_risk_flag": True
    }
    res2 = detector.evaluate(attack_payload)
    print("Test 2 (Severe Anomaly):", res2)
    assert res2["risk_level"] == "CRITICAL", f"Expected CRITICAL, got {res2['risk_level']}"
    assert res2["risk_score"] >= 0.70, f"Expected >= 0.70, got {res2['risk_score']}"
    assert "HIGH_RISK_SHELL_DESTINATION" in res2["triggered_factors"]

    # Case 3: Sample-moment Z-score using historical_amounts (Flagged for review)
    review_payload = {
        "amount": 220.00,
        "historical_amounts": [45.0, 52.0, 48.0, 55.0, 50.0],
        "recent_velocity": 3,
        "recipient_type": "PERSONAL",
        "ip_risk_flag": False
    }
    res3 = detector.evaluate(review_payload)
    print("Test 3 (Sample-Moment Outlier):", res3)
    assert res3["risk_level"] == "CRITICAL", f"Expected CRITICAL, got {res3['risk_level']}"
    assert res3["z_score"] > 2.85, f"Expected Z-score > 2.85, got {res3['z_score']}"

    print("ALL PYTHON RISK DETECTOR TESTS PASSED (3/3)!")

if __name__ == '__main__':
    run_tests()
