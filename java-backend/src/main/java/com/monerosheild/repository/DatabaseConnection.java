package com.monerosheild.repository;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseConnection {

    // Persistent embedded H2 database located in ./data/monero_sheild_db
    private static final String DB_URL = "jdbc:h2:./data/monero_sheild_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL";
    private static final String DB_USER = "sa";
    private static final String DB_PASS = "";

    static {
        try {
            Class.forName("org.h2.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("H2 Database driver not found", e);
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
    }

    public static void initializeDatabase() {
        try {
            Files.createDirectories(Paths.get("./data"));
            try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
                // Execute schema.sql
                String schemaSql = readFileContent("../../sql/schema.sql", "../sql/schema.sql", "sql/schema.sql");
                if (schemaSql != null) {
                    for (String sql : schemaSql.split(";")) {
                        if (!sql.trim().isEmpty()) {
                            stmt.execute(sql.trim());
                        }
                    }
                }

                // Check if accounts need initial seeding
                var rs = stmt.executeQuery("SELECT COUNT(*) FROM accounts");
                if (rs.next() && rs.getInt(1) == 0) {
                    String seedSql = readFileContent("../../sql/seed.sql", "../sql/seed.sql", "sql/seed.sql");
                    if (seedSql != null) {
                        for (String sql : seedSql.split(";")) {
                            if (!sql.trim().isEmpty()) {
                                stmt.execute(sql.trim());
                            }
                        }
                    }
                    System.out.println("[Monero-Sheild-DB] Database initialized and seeded successfully.");
                } else {
                    System.out.println("[Monero-Sheild-DB] Database connected with existing transaction records.");
                }
            }
        } catch (Exception e) {
            System.err.println("[Monero-Sheild-DB] Error initializing database: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static String readFileContent(String... candidatePaths) {
        for (String p : candidatePaths) {
            Path path = Paths.get(p);
            if (Files.exists(path)) {
                try {
                    return Files.readString(path, StandardCharsets.UTF_8);
                } catch (Exception ignored) {}
            }
        }
        return null;
    }
}
