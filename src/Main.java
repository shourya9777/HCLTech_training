import java.sql.*;
import java.util.*;

class InvalidAgeException extends Exception {
    public InvalidAgeException(String message) { super(message); }
}

class CourseFullException extends Exception {
    public CourseFullException(String message) { super(message); }
}

abstract class Person {
    private String name;
    private int age;

    protected Person(String name, int age) throws InvalidAgeException {
        if (age < 18) throw new InvalidAgeException("Invalid age");
        this.name = name;
        this.age = age;
    }

    public String getName() { return name; }
    public int getAge() { return age; }
    public abstract String getDetails();
}

class Student extends Person {
    private int studentId;
    private List<String> enrolledCourses;
    static int studentCount = 0;

    public Student(String name, int age, int studentId) throws InvalidAgeException {
        super(name, age);
        this.studentId = studentId;
        this.enrolledCourses = new ArrayList<>();
        studentCount++;
    }

    public void enrollCourse(String courseName) { enrolledCourses.add(courseName); }
    public List<String> getEnrolledCourses() { return enrolledCourses; }

    @Override
    public String getDetails() {
        return "Student ID: " + studentId + ", Name: " + getName()
                + ", Age: " + getAge() + ", Courses: " + enrolledCourses;
    }
}

public class Main {

    // Nested class
    static class Course {
        private String courseName;
        private int capacity;

        public Course(String courseName, int capacity) {
            this.courseName = courseName;
            this.capacity = capacity;
        }

        public String getCourseName() { return courseName; }
        public int getCapacity() { return capacity; }
    }

    private static final String URL = "jdbc:mysql://localhost:3306/university";
    private static final String USER = "root";
    private static final String PASSWORD = "PASSWORD";

    public static void main(String[] args) {
        try (Connection con = DriverManager.getConnection(URL, USER, PASSWORD);
             Scanner sc = new Scanner(System.in)) {

            int n = Integer.parseInt(sc.nextLine().trim());

            for (int i = 0; i < n; i++) {
                String[] p = sc.nextLine().trim().split("\\s+");
                try {
                    switch (p[0]) {
                        case "ADD":
                            addStudent(con, p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                            break;
                        case "ENROLL":
                            enroll(con, Integer.parseInt(p[1]), p[2]);
                            break;
                        case "VIEW_ALL":
                            viewAll(con);
                            break;
                        case "DELETE":
                            deleteStudent(con, Integer.parseInt(p[1]));
                            break;
                        default:
                            System.out.println("Invalid operation");
                    }
                } catch (InvalidAgeException | CourseFullException e) {
                    System.out.println(e.getMessage());
                } catch (SQLException e) {
                    System.out.println("Database error: " + e.getMessage());
                }
            }
        } catch (SQLException e) {
            System.out.println("Connection failed: " + e.getMessage());
        }
    }

    private static void addStudent(Connection con, String name, int age, int id)
            throws SQLException, InvalidAgeException {
        Student s = new Student(name, age, id); // validates age
        String sql = "INSERT INTO students (student_id, name, age) VALUES (?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setString(2, s.getName());
            ps.setInt(3, s.getAge());
            ps.executeUpdate();
            System.out.println("Student added successfully");
        } catch (SQLIntegrityConstraintViolationException e) {
            System.out.println("Student ID already exists");
        }
    }

    private static Course findCourse(Connection con, String courseName) throws SQLException {
        String sql = "SELECT course_name, capacity FROM courses WHERE course_name = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, courseName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Course(rs.getString(1), rs.getInt(2)) : null;
            }
        }
    }

    private static boolean exists(Connection con, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void enroll(Connection con, int id, String courseName)
            throws SQLException, CourseFullException {
        Course course = findCourse(con, courseName);
        if (course == null) {
            System.out.println("Course not found");
            return;
        }
        String countSql = "SELECT COUNT(*) FROM enrollments WHERE course_name = ?";
        try (PreparedStatement ps = con.prepareStatement(countSql)) {
            ps.setString(1, course.getCourseName());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                if (rs.getInt(1) >= course.getCapacity())
                    throw new CourseFullException("Course is full");
            }
        }

        if (!exists(con, "SELECT 1 FROM students WHERE student_id = ?", id)) {
            System.out.println("Student not found");
            return;
        }
        if (exists(con, "SELECT 1 FROM enrollments WHERE student_id = ? AND course_name = ?",
                id, course.getCourseName())) {
            System.out.println("Already enrolled");
            return;
        }

        String sql = "INSERT INTO enrollments (student_id, course_name) VALUES (?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setString(2, course.getCourseName());
            ps.executeUpdate();
            System.out.println("Enrolled successfully");
        }
    }

    private static void viewAll(Connection con) throws SQLException, InvalidAgeException {
        String sql = "SELECT s.student_id, s.name, s.age, c.course_name "
                + "FROM students s "
                + "LEFT JOIN enrollments e ON s.student_id = e.student_id "
                + "LEFT JOIN courses c ON e.course_name = c.course_name "
                + "ORDER BY s.student_id";

        Map<Integer, Student> students = new LinkedHashMap<>();
        int count = Student.studentCount; // loading rows must not add to the total

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("student_id");
                Student s = students.get(id);
                if (s == null) {
                    s = new Student(rs.getString("name"), rs.getInt("age"), id);
                    students.put(id, s);
                }
                String course = rs.getString("course_name");
                if (course != null) s.enrollCourse(course);
            }
        }
        Student.studentCount = count;

        for (Student s : students.values()) System.out.println(s.getDetails());
    }

    private static void deleteStudent(Connection con, int id) throws SQLException {
        con.setAutoCommit(false);
        try (PreparedStatement e = con.prepareStatement("DELETE FROM enrollments WHERE student_id = ?");
             PreparedStatement s = con.prepareStatement("DELETE FROM students WHERE student_id = ?")) {
            e.setInt(1, id);
            e.executeUpdate();
            s.setInt(1, id);
            int rows = s.executeUpdate();
            con.commit();
            if (rows > 0) {
                Student.studentCount = Math.max(0, Student.studentCount - 1);
                System.out.println("Student deleted successfully");
            } else {
                System.out.println("Student not found");
            }
        } catch (SQLException ex) {
            con.rollback();
            throw ex;
        } finally {
            con.setAutoCommit(true);
        }
    }
}