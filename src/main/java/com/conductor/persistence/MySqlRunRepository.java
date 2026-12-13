package com.conductor.persistence;

import com.conductor.llm.Usage;
import com.conductor.persistence.Models.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Stores runs and their events in MySQL using plain JDBC. */
public class MySqlRunRepository implements RunRepository {
    private final String url, user, password;

    public MySqlRunRepository(String url, String user, String password) {
        this.url = url; this.user = user; this.password = password;
        createTables();   // throws if MySQL is unreachable -> caller falls back to memory
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private void createTables() {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS runs (
                  id           INT AUTO_INCREMENT PRIMARY KEY,
                  goal         TEXT         NOT NULL,
                  provider     VARCHAR(30)  NOT NULL,
                  status       VARCHAR(20)  NOT NULL,
                  final_answer TEXT,
                  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""");
            s.execute("""
                CREATE TABLE IF NOT EXISTS run_events (
                  id         INT AUTO_INCREMENT PRIMARY KEY,
                  run_id     INT          NOT NULL,
                  agent_name VARCHAR(30)  NOT NULL,
                  status     VARCHAR(20)  NOT NULL,
                  detail     TEXT,
                  created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                  FOREIGN KEY (run_id) REFERENCES runs(id) ON DELETE CASCADE
                )""");
            // Milestone 2: token/cost report columns. Added to existing Milestone 1 databases too.
            addColumnIfMissing(c, "input_tokens",  "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "output_tokens", "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "cost_usd",      "DECIMAL(12,6) NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "calls",         "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "cache_hits",    "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "retries",       "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "agent",         "VARCHAR(20) NOT NULL DEFAULT ''");   // agent the request was routed to
            addColumnIfMissing(c, "document_name", "VARCHAR(255)");                          // attached PDF
            addColumnIfMissing(c, "document_text", "MEDIUMTEXT");
            addColumnIfMissing(c, "images_json",   "LONGTEXT");                            // attached pictures (base64)
            addColumnIfMissing(c, "image_count",   "INT NOT NULL DEFAULT 0");
            addColumnIfMissing(c, "agent_usage",   "TEXT");                                // per-agent token report (JSON)
            s.execute("ALTER TABLE runs MODIFY COLUMN agent VARCHAR(80) NOT NULL DEFAULT ''");   // several agents: researcher+coder
        } catch (SQLException e) {
            throw new IllegalStateException("MySQL setup failed: " + e.getMessage(), e);
        }
    }

    private void addColumnIfMissing(Connection c, String column, String ddl) throws SQLException {
        String check = "SELECT COUNT(*) FROM information_schema.COLUMNS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'runs' AND COLUMN_NAME = ?";
        try (PreparedStatement ps = c.prepareStatement(check)) {
            ps.setString(1, column);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) return;
            }
        }
        try (Statement s = c.createStatement()) {
            s.execute("ALTER TABLE runs ADD COLUMN " + column + " " + ddl);
        }
    }

    @Override
    public long createRun(String goal, String provider) {
        String sql = "INSERT INTO runs (goal, provider, status) VALUES (?, ?, 'RUNNING')";
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, goal);
            ps.setString(2, provider);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void setAgent(long runId, String agent) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("UPDATE runs SET agent = ? WHERE id = ?")) {
            ps.setString(1, agent);
            ps.setLong(2, runId);
            ps.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void addEvent(long runId, String agentName, String status, String detail) {
        String sql = "INSERT INTO run_events (run_id, agent_name, status, detail) VALUES (?, ?, ?, ?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, runId);
            ps.setString(2, agentName);
            ps.setString(3, status);
            ps.setString(4, detail);
            ps.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void finishRun(long runId, String status, String finalAnswer, Usage usage,
                          java.util.Map<String, Usage> perAgent) {
        Usage u = usage == null ? Usage.EMPTY : usage;
        String sql = "UPDATE runs SET status = ?, final_answer = ?, input_tokens = ?, output_tokens = ?, "
                + "cost_usd = ?, calls = ?, cache_hits = ?, retries = ?, agent_usage = ? WHERE id = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, finalAnswer);
            ps.setInt(3, u.inputTokens());
            ps.setInt(4, u.outputTokens());
            ps.setBigDecimal(5, java.math.BigDecimal.valueOf(u.costUsd()));
            ps.setInt(6, u.calls());
            ps.setInt(7, u.cacheHits());
            ps.setInt(8, u.retries());
            ps.setString(9, toJson(perAgent));
            ps.setLong(10, runId);
            ps.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void setDocument(long runId, String name, String text) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
                "UPDATE runs SET document_name = ?, document_text = ? WHERE id = ?")) {
            ps.setString(1, name);
            ps.setString(2, text);
            ps.setLong(3, runId);
            ps.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public Optional<DocumentRecord> getDocument(long runId) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
                "SELECT document_name, document_text FROM runs WHERE id = ?")) {
            ps.setLong(1, runId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getString("document_text") == null) return Optional.empty();
                return Optional.of(new DocumentRecord(rs.getString("document_name"), rs.getString("document_text")));
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void setImages(long runId, List<com.conductor.llm.ImageData> images) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
                "UPDATE runs SET images_json = ?, image_count = ? WHERE id = ?")) {
            ps.setString(1, JSON.writeValueAsString(images));
            ps.setInt(2, images.size());
            ps.setLong(3, runId);
            ps.executeUpdate();
        } catch (SQLException | com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    @Override
    public List<com.conductor.llm.ImageData> getImages(long runId) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("SELECT images_json FROM runs WHERE id = ?")) {
            ps.setLong(1, runId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getString(1) == null) return List.of();
                return JSON.readValue(rs.getString(1), new com.fasterxml.jackson.core.type.TypeReference<List<com.conductor.llm.ImageData>>() {});
            }
        } catch (SQLException | java.io.IOException e) { throw new IllegalStateException(e); }
    }

    @Override
    public boolean deleteRun(long runId) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("DELETE FROM runs WHERE id = ?")) {
            ps.setLong(1, runId);
            return ps.executeUpdate() > 0;      // run_events rows go too (ON DELETE CASCADE)
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    private static String toJson(java.util.Map<String, Usage> perAgent) {
        try { return JSON.writeValueAsString(perAgent == null ? java.util.Map.of() : perAgent); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { return "{}"; }
    }

    private static java.util.Map<String, Usage> fromJson(String json) {
        if (json == null || json.isBlank()) return java.util.Map.of();
        try {
            return JSON.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<java.util.Map<String, Usage>>() {});
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { return java.util.Map.of(); }
    }

    @Override
    public List<RunSummary> listRuns() {
        List<RunSummary> out = new ArrayList<>();
        String sql = "SELECT id, goal, provider, agent, status, created_at, cost_usd FROM runs ORDER BY id DESC LIMIT 50";
        try (Connection c = connect(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            while (rs.next()) {
                out.add(new RunSummary(rs.getLong("id"), rs.getString("goal"), rs.getString("provider"),
                        rs.getString("agent"), rs.getString("status"), rs.getTimestamp("created_at").toInstant().toString(),
                        rs.getDouble("cost_usd")));
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
        return out;
    }

    @Override
    public Optional<RunDetail> getRun(long runId) {
        try (Connection c = connect()) {
            String goal, provider, agent, status, finalAnswer, createdAt;
            Usage usage;
            java.util.Map<String, Usage> perAgent;
            String documentName;
            int imageCount;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT goal, provider, agent, status, final_answer, created_at, input_tokens, output_tokens, "
                            + "cost_usd, calls, cache_hits, retries, agent_usage, document_name, image_count FROM runs WHERE id = ?")) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    goal = rs.getString("goal");
                    provider = rs.getString("provider");
                    agent = rs.getString("agent");
                    status = rs.getString("status");
                    finalAnswer = rs.getString("final_answer");
                    createdAt = rs.getTimestamp("created_at").toInstant().toString();
                    usage = new Usage(rs.getInt("input_tokens"), rs.getInt("output_tokens"),
                            rs.getDouble("cost_usd"), rs.getInt("calls"), rs.getInt("cache_hits"),
                            rs.getInt("retries"));
                    perAgent = fromJson(rs.getString("agent_usage"));
                    documentName = rs.getString("document_name");
                    imageCount = rs.getInt("image_count");
                }
            }
            List<EventRecord> events = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT agent_name, status, detail, created_at FROM run_events WHERE run_id = ? ORDER BY id")) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        events.add(new EventRecord(rs.getString("agent_name"), rs.getString("status"),
                                rs.getString("detail"), rs.getTimestamp("created_at").toInstant().toString()));
                    }
                }
            }
            return Optional.of(new RunDetail(runId, goal, provider, agent, status, finalAnswer, createdAt, usage, events, perAgent, documentName, imageCount));
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    @Override
    public String storageName() { return "mysql"; }
}
