
import java.sql.*;

public class DatabaseManager {

    private Connection con;

    public DatabaseManager() {
        try {
            con = DriverManager.getConnection(
                "jdbc:sqlite:driver_alerts.db"
            );

            Statement st = con.createStatement();

            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS alerts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "status TEXT," +
                "duration INTEGER," +
                "event_time TEXT DEFAULT CURRENT_TIMESTAMP)"
            );

            System.out.println("Database Connected");

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void save(String status, long duration) {
        try {
            PreparedStatement ps = con.prepareStatement(
                "INSERT INTO alerts(status,duration) VALUES(?,?)"
            );

            ps.setString(1, status);
            ps.setLong(2, duration);

            ps.executeUpdate();

            ps.close();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

public void showRecords() {
    try {
        Statement st = con.createStatement();

        ResultSet rs = st.executeQuery(
            "SELECT * FROM alerts"
        );

        while (rs.next()) {
            System.out.println(
                rs.getInt("id") + " " +
                rs.getString("status") + " " +
                rs.getLong("duration") + " " +
                rs.getString("event_time")
            );
        }

        rs.close();
        st.close();

    } catch (SQLException e) {
        e.printStackTrace();
    }
}

public void close() {
    try {
        if (con != null && !con.isClosed()) {
            con.close();
        }
    } catch (SQLException e) {
        e.printStackTrace();
    }
}

}
