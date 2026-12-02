package com.monerosheild;

import com.monerosheild.algorithm.MoneyMuleGraphDetector;
import com.monerosheild.algorithm.TokenBucketRateLimiter;
import com.monerosheild.controller.TransactionController;
import com.monerosheild.repository.AccountRepository;
import com.monerosheild.repository.DatabaseConnection;
import com.monerosheild.repository.TransactionRepository;
import com.monerosheild.service.PythonBridgeClient;
import com.monerosheild.service.TransactionService;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class MoneroSheildApplication {

    private static final int PORT = 8080;
    private static final String PYTHON_SERVICE_URL = "http://localhost:5050";

    public static void main(String[] args) {
        System.out.println("============================================================================");
        System.out.println("   MONERO-SHEILD : INTELLIGENT TRANSACTION & FRAUD ENGINE (JAVA 23 BACKEND)");
        System.out.println("============================================================================");

        try {
            // 1. Initialize Embedded ACID SQL Database (H2)
            System.out.println("[1/4] Booting Embedded SQL Database & Running Migrations...");
            DatabaseConnection.initializeDatabase();

            // 2. Initialize Core Repositories & Algorithms
            System.out.println("[2/4] Initializing Token Bucket & Graph Cycle Detection Algorithms...");
            AccountRepository accountRepo = new AccountRepository();
            TransactionRepository txRepo = new TransactionRepository();

            // Token bucket: 5 capacity, 1.5 tokens/sec refill rate
            TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter(5.0, 1.5);
            MoneyMuleGraphDetector graphDetector = new MoneyMuleGraphDetector();
            PythonBridgeClient pythonBridge = new PythonBridgeClient(PYTHON_SERVICE_URL);

            // Seed initial graph edges
            graphDetector.addEdge("ACC-1001", "ACC-1003");
            graphDetector.addEdge("ACC-1002", "ACC-1003");
            graphDetector.addEdge("ACC-1005", "ACC-1004");

            // 3. Initialize Transaction Service Orchestrator
            System.out.println("[3/4] Wiring Layered Services & Python Microservice Bridge...");
            TransactionService txService = new TransactionService(
                    accountRepo, txRepo, rateLimiter, graphDetector, pythonBridge
            );

            // 4. Start High-Throughput HTTP Server with Java Virtual Threads
            System.out.println("[4/4] Starting Web Server on Port " + PORT + " with Virtual Threads...");
            HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
            TransactionController controller = new TransactionController(accountRepo, txRepo, txService, graphDetector);

            server.createContext("/", controller);
            // Java 21+ Virtual Threads: Lightweight, near-infinite concurrency
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();

            System.out.println("----------------------------------------------------------------------------");
            System.out.println("  ✓ Java 23 Backend Online: http://localhost:" + PORT);
            System.out.println("  ✓ Live Interactive Control Center: http://localhost:" + PORT);
            System.out.println("  ✓ REST API Endpoints: /api/accounts, /api/transactions, /api/graph, /api/audit");
            System.out.println("  ✓ Python AI Risk Microservice Target: " + PYTHON_SERVICE_URL);
            System.out.println("----------------------------------------------------------------------------");
            System.out.println("Press Ctrl+C to terminate server gracefully.");

        } catch (Exception e) {
            System.err.println("Fatal startup exception: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
