package com.monerosheild.service;

import com.monerosheild.model.RiskScoreResult;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Non-blocking IPC Bridge Client to the Python AI Risk Microservice.
 */
public class PythonBridgeClient {

    private final String pythonEndpointUrl;

    public PythonBridgeClient(String pythonEndpointUrl) {
        this.pythonEndpointUrl = pythonEndpointUrl;
    }

    public RiskScoreResult evaluateRisk(String senderId, String recipientId, double amount,
                                        double baselineAvg, int recentVelocity, String recipientType, boolean ipAnomaly) {
        try {
            JSONObject req = new JSONObject();
            req.put("sender_id", senderId);
            req.put("recipient_id", recipientId);
            req.put("amount", amount);
            req.put("baseline_avg", baselineAvg);
            req.put("recent_velocity", recentVelocity);
            req.put("recipient_type", recipientType);
            req.put("ip_risk_flag", ipAnomaly);

            URL url = URI.create(pythonEndpointUrl + "/api/score").toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setConnectTimeout(1200);
            conn.setReadTimeout(1500);
            conn.setDoOutput(true);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(req.toString().getBytes(StandardCharsets.UTF_8));
            }

            if (conn.getResponseCode() == 200) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);

                    JSONObject res = new JSONObject(sb.toString());
                    List<String> factors = new ArrayList<>();
                    JSONArray arr = res.optJSONArray("triggered_factors");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) factors.add(arr.getString(i));
                    }

                    return new RiskScoreResult(
                            res.optDouble("risk_score", 0.05),
                            res.optString("risk_level", "LOW"),
                            res.optString("verdict", "APPROVE"),
                            res.optDouble("z_score", 0.0),
                            factors
                    );
                }
            }
        } catch (Exception e) {
            System.err.println("[PythonBridgeClient] Python service unavailable, using Java Fallback Heuristic: " + e.getMessage());
        }

        // Resilient Fallback Heuristic in pure Java if Python service is offline
        double fallbackRisk = (amount > baselineAvg * 3.0) ? 0.75 : 0.10;
        List<String> fallbackFactors = new ArrayList<>();
        if (amount > baselineAvg * 3.0) fallbackFactors.add("JAVA_FALLBACK_HIGH_AMOUNT");
        if (recentVelocity >= 4) fallbackFactors.add("JAVA_FALLBACK_VELOCITY_BURST");

        return new RiskScoreResult(
                fallbackRisk,
                fallbackRisk > 0.5 ? "ELEVATED" : "LOW",
                fallbackRisk > 0.5 ? "FLAG_FOR_REVIEW" : "APPROVE",
                0.0,
                fallbackFactors
        );
    }
}
