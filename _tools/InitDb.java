import java.sql.*;
import java.nio.file.*;

public class InitDb {
    public static void main(String[] args) throws Exception {
        String jdbcUrl = "jdbc:mysql://127.0.0.1:3306/?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false";
        String sql = Files.readString(Path.of("D:/shuiwu/water-supply-platform/sql/init.sql"));

        // 切掉 CREATE DATABASE 语句（已存在），只执行 USE + 表DDL + 样例数据
        try (Connection c = DriverManager.getConnection(jdbcUrl, "root", "123456")) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                // 逐行执行（因为 init.sql 里有分号分隔的多语句）
                String[] batches = sql.split(";");
                int count = 0;
                for (String batch : batches) {
                    String t = batch.trim();
                    if (t.isEmpty()) continue;
                    // 跳过 CREATE DATABASE
                    if (t.toUpperCase().startsWith("CREATE DATABASE")) continue;
                    s.execute(t);
                    count++;
                }
                c.commit();
                System.out.println("OK: executed " + count + " statements");
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }

        // 验证表是否创建成功
        try (Connection c = DriverManager.getConnection(jdbcUrl, "root", "123456");
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SHOW TABLES FROM water_platform")) {
            System.out.println("Tables in water_platform:");
            while (rs.next()) System.out.println("  " + rs.getString(1));
        }
    }
}