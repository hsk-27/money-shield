package com.monerosheild.controller;

import com.monerosheild.algorithm.MoneyMuleGraphDetector;
import com.monerosheild.model.Account;
import com.monerosheild.model.Transaction;
import com.monerosheild.repository.AccountRepository;
import com.monerosheild.repository.DatabaseConnection;
import com.monerosheild.repository.TransactionRepository;
import com.monerosheild.service.TransactionService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TransactionController implements HttpHandler {

    private final AccountRepository accountRepo;
    private final TransactionRepository txRepo;
    private final TransactionService txService;
    private final MoneyMuleGraphDetector graphDetector;

    public TransactionController(AccountRepository accountRepo,
                                 TransactionRepository txRepo,
                                 TransactionService txService,
                                 MoneyMuleGraphDetector graphDetector) {
        this.accountRepo = accountRepo;
        this.txRepo = txRepo;
        this.txService = txService;
        this.graphDetector = graphDetector;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        // Enable CORS
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        try {
            if ("/api/status".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleStatus(exchange);
            } else if ("/api/accounts".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleGetAccounts(exchange);
            } else if ("/api/transactions".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleGetTransactions(exchange);
            } else if ("/api/transactions".equals(path) && "POST".equalsIgnoreCase(method)) {
                handleCreateTransaction(exchange);
            } else if ("/api/graph".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleGetGraph(exchange);
            } else if ("/api/audit".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleGetAudit(exchange);
            } else if ("/api/reset".equals(path) && "POST".equalsIgnoreCase(method)) {
                handleReset(exchange);
            } else if (path.equals("/") || path.startsWith("/dashboard") || path.endsWith(".html") || path.endsWith(".js") || path.endsWith(".css")) {
                handleStaticFile(exchange, path);
            } else {
                sendJsonResponse(exchange, 404, new JSONObject().put("error", "Route not found: " + path));
            }
        } catch (Exception e) {
            e.printStackTrace();
            sendJsonResponse(exchange, 500, new JSONObject().put("error", e.getMessage()));
        }
    }

    private void handleStatus(HttpExchange exchange) throws IOException {
        JSONObject res = new JSONObject();
        res.put("status", "ACTIVE");
        res.put("engine", "Monero-Sheild High-Throughput Risk Engine");
        res.put("javaVersion", System.getProperty("java.version"));
        res.put("activeGraphNodes", graphDetector.getSnapshot().size());
        sendJsonResponse(exchange, 200, res);
    }

    private void handleGetAccounts(HttpExchange exchange) throws IOException {
        List<Account> accounts = accountRepo.findAll();
        JSONArray arr = new JSONArray();
        for (Account a : accounts) {
            JSONObject obj = new JSONObject();
            obj.put("accountId", a.getAccountId());
            obj.put("ownerName", a.getOwnerName());
            obj.put("accountType", a.getAccountType());
            obj.put("balance", a.getBalance());
            obj.put("currency", a.getCurrency());
            obj.put("riskTier", a.getRiskTier());
            arr.put(obj);
        }
        sendJsonResponse(exchange, 200, new JSONObject().put("accounts", arr));
    }

    private void handleGetTransactions(HttpExchange exchange) throws IOException {
        List<Transaction> list = txRepo.findRecent(25);
        JSONArray arr = new JSONArray();
        for (Transaction t : list) {
            JSONObject obj = new JSONObject();
            obj.put("txId", t.getTxId());
            obj.put("senderId", t.getSenderId());
            obj.put("recipientId", t.getRecipientId());
            obj.put("amount", t.getAmount());
            obj.put("currency", t.getCurrency());
            obj.put("timestamp", t.getTimestamp().toString());
            obj.put("status", t.getStatus());
            obj.put("riskScore", t.getRiskScore());
            obj.put("decision", t.getDecision());
            obj.put("flagReason", t.getFlagReason());
            arr.put(obj);
        }
        sendJsonResponse(exchange, 200, new JSONObject().put("transactions", arr));
    }

    private void handleCreateTransaction(HttpExchange exchange) throws IOException {
        InputStream is = exchange.getRequestBody();
        String body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        JSONObject req = new JSONObject(body);

        String senderId = req.getString("senderId");
        String recipientId = req.getString("recipientId");
        BigDecimal amount = req.getBigDecimal("amount");
        boolean ipAnomaly = req.optBoolean("ipAnomaly", false);

        TransactionService.ProcessResult result = txService.processTransaction(senderId, recipientId, amount, ipAnomaly);

        JSONObject res = new JSONObject();
        res.put("success", result.success);
        res.put("txId", result.txId);
        res.put("status", result.status);
        res.put("decision", result.decision);
        res.put("riskScore", result.riskScore);
        res.put("reason", result.reason);
        if (result.factors != null) res.put("factors", new JSONArray(result.factors));
        if (result.cyclePath != null) res.put("cyclePath", new JSONArray(result.cyclePath));

        sendJsonResponse(exchange, result.httpStatusCode, res);
    }

    private void handleGetGraph(HttpExchange exchange) throws IOException {
        Map<String, Set<String>> snapshot = graphDetector.getSnapshot();
        JSONArray nodesArr = new JSONArray();
        JSONArray edgesArr = new JSONArray();

        Set<String> allNodes = snapshot.keySet();
        for (String node : allNodes) {
            Account acc = accountRepo.findById(node);
            JSONObject n = new JSONObject();
            n.put("id", node);
            n.put("label", acc != null ? acc.getOwnerName() : node);
            n.put("type", acc != null ? acc.getAccountType() : "UNKNOWN");
            nodesArr.put(n);
        }

        for (Map.Entry<String, Set<String>> entry : snapshot.entrySet()) {
            for (String target : entry.getValue()) {
                JSONObject edge = new JSONObject();
                edge.put("from", entry.getKey());
                edge.put("to", target);
                edgesArr.put(edge);
            }
        }

        JSONObject res = new JSONObject();
        res.put("nodes", nodesArr);
        res.put("edges", edgesArr);
        sendJsonResponse(exchange, 200, res);
    }

    private void handleGetAudit(HttpExchange exchange) throws IOException {
        JSONArray arr = new JSONArray();
        String sql = "SELECT audit_id, tx_id, rule_code, severity, anomaly_details, recorded_at " +
                     "FROM fraud_audit_ledger ORDER BY recorded_at DESC LIMIT 20";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                JSONObject item = new JSONObject();
                item.put("auditId", rs.getInt("audit_id"));
                item.put("txId", rs.getString("tx_id"));
                item.put("ruleCode", rs.getString("rule_code"));
                item.put("severity", rs.getString("severity"));
                item.put("details", rs.getString("anomaly_details"));
                item.put("timestamp", rs.getTimestamp("recorded_at").toString());
                arr.put(item);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        sendJsonResponse(exchange, 200, new JSONObject().put("auditLogs", arr));
    }

    private void handleReset(HttpExchange exchange) throws IOException {
        try (Connection conn = DatabaseConnection.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM fraud_audit_ledger");
            stmt.execute("DELETE FROM graph_edges");
            stmt.execute("DELETE FROM transactions");
            stmt.execute("UPDATE accounts SET balance = 14500.00 WHERE account_id = 'ACC-1001'");
            stmt.execute("UPDATE accounts SET balance = 8200.50 WHERE account_id = 'ACC-1002'");
            stmt.execute("UPDATE accounts SET balance = 95000.00 WHERE account_id = 'ACC-1003'");
            stmt.execute("UPDATE accounts SET balance = 34200.00 WHERE account_id = 'ACC-1004'");
            stmt.execute("UPDATE accounts SET balance = 6100.00 WHERE account_id = 'ACC-1005'");
            stmt.execute("UPDATE accounts SET balance = 12000.00 WHERE account_id = 'MULE-901'");
            stmt.execute("UPDATE accounts SET balance = 11500.00 WHERE account_id = 'MULE-902'");
            stmt.execute("UPDATE accounts SET balance = 10800.00 WHERE account_id = 'MULE-903'");
        } catch (Exception e) {
            e.printStackTrace();
        }
        graphDetector.reset();
        sendJsonResponse(exchange, 200, new JSONObject().put("status", "RESET_COMPLETE"));
    }

    private void handleStaticFile(HttpExchange exchange, String requestPath) throws IOException {
        String target = requestPath.equals("/") ? "dashboard/index.html" : requestPath.replaceFirst("^/", "");
        if (target.startsWith("dashboard/") && !target.endsWith(".html")) {
            target = "dashboard/index.html";
        }

        String[] searchPaths = {"../../" + target, "../" + target, target, "dashboard/index.html"};
        Path foundPath = null;
        for (String p : searchPaths) {
            Path path = Paths.get(p);
            if (Files.exists(path) && !Files.isDirectory(path)) {
                foundPath = path;
                break;
            }
        }

        if (foundPath != null) {
            byte[] bytes = Files.readAllBytes(foundPath);
            String contentType = "text/html; charset=UTF-8";
            if (foundPath.toString().endsWith(".css")) contentType = "text/css";
            else if (foundPath.toString().endsWith(".js")) contentType = "application/javascript";
            else if (foundPath.toString().endsWith(".json")) contentType = "application/json";

            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } else {
            sendJsonResponse(exchange, 404, new JSONObject().put("error", "File not found: " + target));
        }
    }

    private void sendJsonResponse(HttpExchange exchange, int status, JSONObject json) throws IOException {
        byte[] bytes = json.toString(2).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
