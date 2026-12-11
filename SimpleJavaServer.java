import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

/**
 * A simple Java HTTP server for the Network Simulator.
 *
 * This server does two things:
 * 1. Serves the static `index.html` file.
 * 2. Provides a JSON API for the frontend to interact with the MySQL database.
 *
 * It uses the built-in `com.sun.net.httpserver`, so no external libraries are
 * needed besides the MySQL driver.
 *
 * MAKE SURE TO COMPILE AND RUN WITH THE MYSQL-CONNECTOR-J.JAR IN YOUR CLASSPATH!
 *
 * Compile:
 * javac -cp ".;mysql-connector-j-8.4.0.jar" SimpleJavaServer.java
 *
 * Run:
 * java -cp ".;mysql-connector-j-8.4.0.jar" SimpleJavaServer
 */
public class SimpleJavaServer {

    // --- ============================ ---
    // --- DATABASE CONFIGURATION ---
    // --- ============================ ---
    private static final String DB_URL = System.getenv("DB_URL");
    private static final String DB_USER = System.getenv("DB_USER");
    private static final String DB_PASSWORD = System.getenv("DB_PASSWORD");

    private static void initializeDatabase() throws SQLException {
        try (Connection connection = getDbConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS knowledge_base (
                    id BIGINT PRIMARY KEY AUTO_INCREMENT,
                    problem TEXT NOT NULL, solution TEXT NOT NULL,
                    source TEXT, added_by TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                ) CHARACTER SET utf8mb4
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS forum_posts (
                    id BIGINT PRIMARY KEY AUTO_INCREMENT,
                    title TEXT NOT NULL, details TEXT NOT NULL, author_id TEXT,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                ) CHARACTER SET utf8mb4
                """);
        }
    }

    public static void main(String[] args) throws IOException, SQLException {
        // Test the JDBC driver
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            System.err.println("\nMySQL JDBC Driver not found!");
            System.err.println("Please make sure you have added the MySQL Connector/J .jar file to your classpath.");
            System.err.println("\nExample command (Windows):");
            System.err.println("  java -cp \".;mysql-connector-j-9.5.0.jar\" SimpleJavaServer");
            System.err.println("\nExample command (macOS/Linux):");
            System.err.println("  java -cp \".:mysql-connector-j-9.5.0.jar\" SimpleJavaServer\n");
            return;
        }
        System.out.println("MySQL JDBC Driver loaded successfully.");

        initializeDatabase();
        HttpServer server = HttpServer.create(new InetSocketAddress(8000), 0);
        System.out.println("Server started on http://localhost:8000");

        // --- API Handlers ---
        server.createContext("/api/analyze", new AnalyzeHandler());
        server.createContext("/api/kb/save", new KbSaveHandler());
        server.createContext("/api/kb/all", new KbGetAllHandler());
        server.createContext("/api/forum/save", new ForumSaveHandler());
        server.createContext("/api/forum/all", new ForumGetAllHandler());

        // --- Static File Handler (for index.html) ---
        server.createContext("/", new StaticFileHandler());

        server.setExecutor(null); // creates a default executor
        server.start();
    }

    /**
     * Gets a connection to the MySQL database.
     */
    private static Connection getDbConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    /**
     * Handles serving the static `index.html` file.
     */
    static class StaticFileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String requestedPath = exchange.getRequestURI().getPath();
            String filePath = "index.html"; // Default file

            if (!"/".equals(requestedPath)) {
                // In a real server, you'd check for other files (css, js, images)
                // For this app, we only serve index.html
                filePath = requestedPath.substring(1);
            }
            
            // Only allow serving index.html for security
            if (!filePath.equals("index.html")) {
                sendResponse(exchange, 404, "text/plain", "404 Not Found");
                return;
            }

            File file = new File(filePath);
            if (file.exists() && !file.isDirectory()) {
                exchange.sendResponseHeaders(200, file.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    Files.copy(file.toPath(), os);
                }
            } else {
                String response = "404 - Not Found. Make sure index.html is in the same directory as the server.";
                sendResponse(exchange, 404, "text/plain", response);
            }
        }
    }

    /**
     * Handles the AI analysis request.
     * POST /api/analyze
     * Body: "problem=...text..."
     */
    static class AnalyzeHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            String requestBody = readRequestBody(exchange);
            Map<String, String> params = parseFormData(requestBody);
            String problem = params.getOrDefault("problem", "");

            // Use the same rule-based "AI" from the Swing app
            String solution = analyzeProblem(problem);

            // Create JSON response manually
            // (Using a library like Gson would be easier, but this avoids external deps)
            String jsonResponse = "{" +
                    "\"problem\": \"" + escapeJson(problem) + "\"," +
                    "\"solution\": \"" + escapeJson(solution) + "\"," +
                    "\"source\": \"Local Java AI\"" +
                    "}";

            sendResponse(exchange, 200, "application/json", jsonResponse);
        }

        private String analyzeProblem(String problem) {
            String p = problem.toLowerCase();
            
            if (p.contains("wifi") && (p.contains("no internet") || p.contains("can't connect"))) {
                return "<h3>Common Connectivity Issue</h3>" +
                       "<p>Here are the most likely steps:</p>" +
                       "<ul>" +
                       "<li><strong>Reboot Your Router:</strong> Unplug your WiFi router and your modem from power. Wait 30 seconds, then plug the modem back in. Wait for it to fully connect (all lights stable), then plug the router back in.</li>" +
                       "<li><strong>Forget and Reconnect:</strong> On your device (computer or phone), go to WiFi settings, 'Forget' your network, and then try to connect again by entering the password.</li>" +
                       "<li><strong>Check Other Devices:</strong> See if other devices in your home can access the internet. If they can't, the problem is with your router or Internet Service Provider (ISP). If they can, the problem is with this specific device.</li>" +
                       "</ul>";
            }
            if (p.contains("router") && p.contains("blinking") && (p.contains("orange") || p.contains("red"))) {
                return "<h3>Router Error Light</h3>" +
                       "<p>A blinking orange or red light on a router usually indicates a problem with the internet signal coming *into* your house.</p>" +
                       "<ul>" +
                       "<li><strong>Check Cable Connections:</strong> Ensure the main cable (Coax or Ethernet) coming from the wall is securely fastened to your modem and router.</li>" +
                       "<li><strong>Reboot:</strong> Perform a full modem and router reboot (as described in the 'no internet' solution).</li>" +
                       "<li><strong>Contact Your ISP:</strong> If the light remains orange or red after a reboot, it's highly likely there is an outage in your area or a problem with your line. You will need to contact your Internet Service Provider (e.g., Comcast, AT&T, etc.).</li>" +
                       "</ul>";
            }
            if (p.contains("slow") && (p.contains("speed") || p.contains("internet") || p.contains("wifi"))) {
                return "<h3>Diagnosing Slow Speeds</h3>" +
                       "<p>Slow internet speeds can be frustrating. Let's isolate the cause:</p>" +
                       "<ul>" +
                       "<li><strong>Run a Speed Test:</strong> Go to a website like 'Speedtest.net' or 'fast.com' to get a baseline number for your download/upload speed.</li>" +
                       "<li><strong>Check for Bandwidth Hogs:</strong> Is someone else in the house streaming 4K video, downloading large files, or gaming? This can consume all the bandwidth. Try pausing those activities.</li>" + // Corrected closing tag
                       "<li><strong>Move Closer:</strong> If you are on WiFi, move your device closer to the router. Walls and distance can severely degrade the signal.</li>" +
                       "<li><strong>Use an Ethernet Cable:</strong> If possible, plug your computer directly into the router with an Ethernet cable. If the speed is fast when wired, the problem is your WiFi signal. If it's still slow, the problem is with your router or ISP.</li>" +
                       "</ul>";
            }

            return "<h3>Unrecognized Problem</h3>" +
                   "<p>I'm sorry, I'm not familiar with that specific problem pattern. Here are some general tips:</p>" +
                   "<ul>" +
                   "<li>Restart your computer/device.</li>" +
                   "<li>Restart your router and modem.</li>" +
                   "<li>Check all physical cable connections.</li>" +
                   "</ul>" +
                   "<p>I've enabled the buttons to <strong>Save to Knowledge Base</strong> or <strong>Post to Community Forum</strong> to ask for help.</p>";
        }
    }

    /**
     * Handles saving a new KB entry.
     * POST /api/kb/save
     * Body: "problem=...&solution=...&source=..."
     */
    static class KbSaveHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            String requestBody = readRequestBody(exchange);
            Map<String, String> params = parseFormData(requestBody);

            String sql = "INSERT INTO knowledge_base (problem, solution, source, added_by) VALUES (?, ?, ?, ?)";

            try (Connection conn = getDbConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                
                pstmt.setString(1, params.getOrDefault("problem", ""));
                pstmt.setString(2, params.getOrDefault("solution", ""));
                pstmt.setString(3, params.getOrDefault("source", "User"));
                pstmt.setString(4, "JavaServerUser"); // In a real app, you'd have auth
                
                int rowsAffected = pstmt.executeUpdate();

                if (rowsAffected > 0) {
                    sendResponse(exchange, 201, "application/json", "{\"status\": \"success\", \"message\": \"KB entry created\"}");
                } else {
                    sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Failed to create KB entry\"}");
                }
            } catch (SQLException e) {
                // UPDATED: Added full error printing to the console
                System.err.println("--- DATABASE ERROR (KbSaveHandler) ---");
                e.printStackTrace(); // This will print the full error trace
                System.err.println("----------------------------------------");
                sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Database error: " + e.getMessage() + "\"}");
            }
        }
    }

    /**
     * Handles getting all KB entries.
     * GET /api/kb/all
     */
    static class KbGetAllHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            String sql = "SELECT problem, solution, source, added_by, created_at FROM knowledge_base ORDER BY created_at DESC";
            StringBuilder jsonArray = new StringBuilder("[");

            try (Connection conn = getDbConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {

                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        jsonArray.append(",");
                    }
                    first = false;
                    jsonArray.append("{");
                    jsonArray.append("\"problem\": \"").append(escapeJson(rs.getString("problem"))).append("\",");
                    jsonArray.append("\"solution\": \"").append(escapeJson(rs.getString("solution"))).append("\",");
                    jsonArray.append("\"source\": \"").append(escapeJson(rs.getString("source"))).append("\",");
                    jsonArray.append("\"added_by\": \"").append(escapeJson(rs.getString("added_by"))).append("\",");
                    jsonArray.append("\"created_at\": \"").append(escapeJson(rs.getTimestamp("created_at").toString())).append("\"");
                    jsonArray.append("}");
                }
            } catch (SQLException e) {
                // UPDATED: Added full error printing to the console
                System.err.println("--- DATABASE ERROR (KbGetAllHandler) ---");
                e.printStackTrace(); // This will print the full error trace
                System.err.println("----------------------------------------");
                sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Database error: " + e.getMessage() + "\"}");
                return;
            }

            jsonArray.append("]");
            sendResponse(exchange, 200, "application/json", jsonArray.toString());
        }
    }

    /**
     * Handles saving a new forum post.
     * POST /api/forum/save
     * Body: "title=...&details=..."
     */
    static class ForumSaveHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
             if (!"POST".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            String requestBody = readRequestBody(exchange);
            Map<String, String> params = parseFormData(requestBody);

            String sql = "INSERT INTO forum_posts (title, details, author_id) VALUES (?, ?, ?)";

            try (Connection conn = getDbConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                
                pstmt.setString(1, params.getOrDefault("title", ""));
                pstmt.setString(2, params.getOrDefault("details", ""));
                pstmt.setString(3, "JavaServerUser"); // In a real app, you'd have auth
                
                int rowsAffected = pstmt.executeUpdate();

                if (rowsAffected > 0) {
                    sendResponse(exchange, 201, "application/json", "{\"status\": \"success\", \"message\": \"Forum post created\"}");
                } else {
                    sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Failed to create forum post\"}");
                }
            } catch (SQLException e) {
                // UPDATED: Added full error printing to the console
                System.err.println("--- DATABASE ERROR (ForumSaveHandler) ---");
                e.printStackTrace(); // This will print the full error trace
                System.err.println("----------------------------------------");
                sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Database error: " + e.getMessage() + "\"}");
            }
        }
    }

    /**
     * Handles getting all forum posts.
     * GET /api/forum/all
     */
    static class ForumGetAllHandler implements HttpHandler {
         @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equals(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            String sql = "SELECT title, details, author_id, created_at FROM forum_posts ORDER BY created_at DESC";
            StringBuilder jsonArray = new StringBuilder("[");

            try (Connection conn = getDbConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {

                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        jsonArray.append(",");
                    }
                    first = false;
                    jsonArray.append("{");
                    jsonArray.append("\"title\": \"").append(escapeJson(rs.getString("title"))).append("\",");
                    jsonArray.append("\"details\": \"").append(escapeJson(rs.getString("details"))).append("\",");
                    jsonArray.append("\"author_id\": \"").append(escapeJson(rs.getString("author_id"))).append("\",");
                    jsonArray.append("\"created_at\": \"").append(escapeJson(rs.getTimestamp("created_at").toString())).append("\"");
                    jsonArray.append("}");
                }
            } catch (SQLException e) {
                // UPDATED: Added full error printing to the console
                System.err.println("--- DATABASE ERROR (ForumGetAllHandler) ---");
                e.printStackTrace(); // This will print the full error trace
                System.err.println("----------------------------------------");
                sendResponse(exchange, 500, "application/json", "{\"status\": \"error\", \"message\": \"Database error: " + e.getMessage() + "\"}");
                return;
            }

            jsonArray.append("]");
            sendResponse(exchange, 200, "application/json", jsonArray.toString());
        }
    }


    // --- ============================ ---
    // --- UTILITY METHODS ---
    // --- ============================ ---

    /**
     * Sends a complete HTTP response.
     */
    private static void sendResponse(HttpExchange exchange, int statusCode, String contentType, String response) throws IOException {
        // This is the line I fixed. It used to be "..set"
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
        // Set CORS headers to allow the browser (from file:// or localhost) to call the API
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type,Authorization");

        // Handle preflight OPTIONS request
        if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1); // No Content
            return;
        }

        byte[] responseBytes = response.getBytes("UTF-8");
        exchange.sendResponseHeaders(statusCode, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    /**
     * Reads the body of an HTTP request.
     */
    private static String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            byte[] bytes = is.readAllBytes();
            return new String(bytes, "UTF-8");
        }
    }

    /**
     * Parses a simple x-www-form-urlencoded string.
     */
    private static Map<String, String> parseFormData(String formData) throws UnsupportedEncodingException {
        Map<String, String> map = new HashMap<>();
        if (formData == null || formData.trim().isEmpty()) {
            return map;
        }

        String[] pairs = formData.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf("=");
            if (idx != -1) {
                String key = URLDecoder.decode(pair.substring(0, idx), "UTF-8");
                String value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8");
                map.put(key, value);
            }
        }
        return map;
    }

    /**
     * Escapes a string for safe inclusion in a JSON object.
     */
    private static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}

