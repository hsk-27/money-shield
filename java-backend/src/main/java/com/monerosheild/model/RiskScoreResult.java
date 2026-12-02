package com.monerosheild.model;

import java.util.List;

public class RiskScoreResult {
    private double riskScore;
    private String riskLevel;
    private String verdict;
    private double zScore;
    private List<String> triggeredFactors;

    public RiskScoreResult(double riskScore, String riskLevel, String verdict, double zScore, List<String> triggeredFactors) {
        this.riskScore = riskScore;
        this.riskLevel = riskLevel;
        this.verdict = verdict;
        this.zScore = zScore;
        this.triggeredFactors = triggeredFactors;
    }

    public double getRiskScore() { return riskScore; }
    public String getRiskLevel() { return riskLevel; }
    public String getVerdict() { return verdict; }
    public double getZScore() { return zScore; }
    public List<String> getTriggeredFactors() { return triggeredFactors; }
}
