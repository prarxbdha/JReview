package com.prarxbdha.jreview;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The only class that talks to MySQL, using plain JDBC.
 *
 * Every method follows the same three steps:
 *   1. open a connection,
 *   2. run one SQL statement,
 *   3. close everything (try-with-resources does this for us).
 */
public class ReviewRepository {

    private final String url;
    private final String user;
    private final String password;

    public ReviewRepository(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Creates the table on first run. Same SQL as schema.sql. */
    public void createTableIfMissing() throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS reviews (
                    id         INT AUTO_INCREMENT PRIMARY KEY,
                    text       TEXT        NOT NULL,
                    verdict    VARCHAR(10) NOT NULL,
                    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """;
        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /** INSERT one review. The ? placeholders protect against SQL injection. */
    public void save(String text, Verdict verdict) throws SQLException {
        String sql = "INSERT INTO reviews (text, verdict) VALUES (?, ?)";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, text);
            statement.setString(2, verdict.name());
            statement.executeUpdate();
        }
    }

    /** SELECT every saved review, oldest first. */
    public List<SavedReview> findAll() throws SQLException {
        String sql = "SELECT id, text, verdict, created_at FROM reviews ORDER BY id";
        List<SavedReview> reviews = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                reviews.add(new SavedReview(
                        rows.getInt("id"),
                        rows.getString("text"),
                        Verdict.valueOf(rows.getString("verdict")),
                        rows.getTimestamp("created_at").toLocalDateTime()));
            }
        }
        return reviews;
    }

    /** How many reviews have each verdict, counted by MySQL with GROUP BY. */
    public Map<Verdict, Integer> countByVerdict() throws SQLException {
        String sql = "SELECT verdict, COUNT(*) AS total FROM reviews GROUP BY verdict";
        Map<Verdict, Integer> counts = new EnumMap<>(Verdict.class);
        for (Verdict verdict : Verdict.values()) {
            counts.put(verdict, 0);
        }
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                counts.put(Verdict.valueOf(rows.getString("verdict")), rows.getInt("total"));
            }
        }
        return counts;
    }
}
