import java.sql.*;
import java.nio.file.*;

public class DbCheck {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:mysql://127.0.0.1:3306/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false";
        try (Connection c = DriverManager.getConnection(url, "root", "123456")) {
            System.out.println("MySQL connected OK");
            try (Statement s = c.createStatement()) {
                ResultSet rs = s.executeQuery("SHOW DATABASES");
                while (rs.next()) System.out.println(" - " + rs.getString(1));
            }
            // 看 water_platform 是否存在
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='water_platform'")) {
                if (rs.next()) System.out.println("water_platform tables = " + rs.getInt(1));
            }
        }
    }
}