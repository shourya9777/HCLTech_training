
    import java.sql.Connection;
import java.sql.DriverManager;

    public class DBTest {

        public static void main(String[] args) {

            String url = "jdbc:mysql://localhost:3306/university";
            String user = "root";
            String password = "PASSWORD";

            try {
                Connection con = DriverManager.getConnection(
                        url, user, password
                );

                System.out.println("Database connected successfully!");

                con.close();

            } catch (Exception e) {
                System.out.println("Connection failed!");
                System.out.println(e.getMessage());
            }
        }
    }
