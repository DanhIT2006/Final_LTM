package Server.db;

import java.sql.*;
import java.util.LinkedHashMap;
import java.util.Map;

public class DatabaseManager {
    private static final String URL = "jdbc:postgresql://localhost:5432/smart_parking";
    private static final String USER = "postgres";
    private static final String PASS = "danh@it2006";

    private Connection conn;

    public DatabaseManager() throws Exception {
        Class.forName("org.postgresql.Driver");
        conn = DriverManager.getConnection(URL, USER, PASS);
        initTables();
        saveLog("SYSTEM", "STARTUP", "SERVER_STARTED");
    }

    // Tự động tạo bảng nếu chưa tồn tại
    private void initTables() throws SQLException {
        String sqlActive = "CREATE TABLE IF NOT EXISTS active_cards (" +
                "card_id VARCHAR(20) PRIMARY KEY, " +
                "time_in VARCHAR(20) NOT NULL)";
        String sqlLogs = "CREATE TABLE IF NOT EXISTS parking_logs (" +
                "id SERIAL PRIMARY KEY, " +
                "card_id VARCHAR(20) NOT NULL, " +
                "action VARCHAR(10) NOT NULL, " +
                "result VARCHAR(30) NOT NULL, " +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sqlActive);
            stmt.execute(sqlLogs);
        }
    }

    // Phục hồi danh sách thẻ đang gửi khi khởi động lại Server
    public Map<String, String> loadActiveCards() {
        Map<String, String> cards = new LinkedHashMap<>();
        String sql = "SELECT card_id, time_in FROM active_cards ORDER BY time_in ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                cards.put(rs.getString("card_id"), rs.getString("time_in"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return cards;
    }

    // Lưu thẻ mới vào bãi
    public void addActiveCard(String cardID, String timeIn) {
        String sql = "INSERT INTO active_cards (card_id, time_in) VALUES (?, ?) " +
                     "ON CONFLICT (card_id) DO UPDATE SET time_in = EXCLUDED.time_in";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardID);
            ps.setString(2, timeIn);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // Xóa thẻ khi xe rời khỏi bãi
    public void removeActiveCard(String cardID) {
        String sql = "DELETE FROM active_cards WHERE card_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardID);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // Xóa toàn bộ thẻ đang gửi (nút Reset Bãi Xe)
    public void clearActiveCards() {
        String sql = "DELETE FROM active_cards";
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // Ghi lịch sử giao dịch vào bảng parking_logs
    public void saveLog(String cardID, String action, String result) {
        String sql = "INSERT INTO parking_logs (card_id, action, result) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cardID);
            ps.setString(2, action);
            ps.setString(3, result);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // Đếm tổng số lượt quẹt thẻ IN/OUT đã lưu trong PostgreSQL
    public int getTotalTransactions() {
        String sql = "SELECT COUNT(*) FROM parking_logs WHERE action IN ('IN', 'OUT')";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }
}