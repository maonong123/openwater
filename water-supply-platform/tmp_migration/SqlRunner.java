import java.nio.file.*;
import java.sql.*;
public class SqlRunner {
    public static void main(String[] a) throws Exception {
        String sql = Files.readString(Path.of(a[0]));
        try (Connection c = DriverManager.getConnection("jdbc:mysql://127.0.0.1:3306/water_platform?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false","root","123456"); Statement s = c.createStatement()) {
            for (String p : sql.split(";")) { String t = p.strip(); if (!t.isEmpty()) { s.execute(t); System.out.println("OK: " + t.substring(0, Math.min(40, t.length())).replace('\n',' ')); } }
            try (ResultSet r = s.executeQuery("SHOW TABLES LIKE 't_inspection'")) { System.out.println("t_inspection exists: " + r.next()); }
        }
    }
}
