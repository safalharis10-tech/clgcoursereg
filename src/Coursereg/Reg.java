package Coursereg;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.io.FileWriter;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.*;

public class Reg {

    public static Connection getConnection() throws SQLException, IOException {
        Properties props = new Properties();
        try (FileInputStream input = new FileInputStream("dbprprties")) {
            props.load(input);
        }

        String url = props.getProperty("db.url");
        String user = props.getProperty("db.username");
        String password = props.getProperty("db.password");

        return DriverManager.getConnection(url, user, password);
    }

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        int choice;

        do {
            System.out.println("\n===== Course Registration System =====");
            System.out.println("1. Enter Student Details");
            System.out.println("2. Register to a Course");
            System.out.println("3. Deregister from a Course");
            System.out.println("4. Print Student Details");
            System.out.println("5. Exit");
            System.out.print("Enter your choice: ");
            choice = sc.nextInt();
            sc.nextLine();

            switch (choice) {
                case 1: enterStudentDetails(sc); break;
                case 2: registerCourse(sc);      break;
                case 3: deregisterCourse(sc);    break;
                case 4: printStudentDetails(sc); break;
                case 5: System.out.println("Exiting... Goodbye!"); break;
                default: System.out.println("Invalid choice. Try again.");
            }
        } while (choice != 5);

        sc.close();
    }

   
    // MENU 1: Enter Student Details
    
    public static void enterStudentDetails(Scanner sc) {
        System.out.print("Enter Student ID: ");
        String studentId = sc.nextLine().trim();

        System.out.print("Enter Student Name: ");
        String studentName = sc.nextLine().trim();

        System.out.print("Enter Department: ");
        String department = sc.nextLine().trim();

        System.out.print("Enter Semester: ");
        int semester = sc.nextInt();
        sc.nextLine();

        // Use INSERT IGNORE to silently skip duplicate student IDs
        String insertSQL = "INSERT IGNORE INTO students (student_id, student_name, department, semester) VALUES (?, ?, ?, ?)";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(insertSQL)) {

            stmt.setString(1, studentId);
            stmt.setString(2, studentName);
            stmt.setString(3, department);
            stmt.setInt(4, semester);

            int rows = stmt.executeUpdate();

            if (rows > 0) {
                System.out.println("Student registered successfully!");
            } else {
                System.out.println("Student ID already exists. Registration skipped.");
            }

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("Config file error: " + e.getMessage());
        }
    }

    
    // MENU 2: Register to a Course
    
    public static void registerCourse(Scanner sc) {
        System.out.print("Enter Student ID: ");
        String studentId = sc.nextLine().trim();

        System.out.print("Enter Course ID to enroll: ");
        String courseId = sc.nextLine().trim();

        try (Connection conn = getConnection()) {

            // Check student exists using COUNT(*)
            PreparedStatement checkStudent = conn.prepareStatement(
                "SELECT COUNT(*) FROM students WHERE student_id = ?");
            checkStudent.setString(1, studentId);
            int studentCount = 0;
            var rs1 = checkStudent.executeQuery();
            if (rs1.next()) studentCount = rs1.getInt(1);
            if (studentCount == 0) {
                System.out.println("Student ID not found. Please register first.");
                return;
            }

            // Check course exists and fetch seat_capacity and prerequisite
            PreparedStatement checkCourse = conn.prepareStatement(
                "SELECT course_name, seat_capacity, prerequisite FROM courses WHERE course_id = ?");
            checkCourse.setString(1, courseId);
            String courseName = null;
            int seatCapacity = 0;
            String prereqId = null;
            var rs2 = checkCourse.executeQuery();
            if (rs2.next()) {
                courseName   = rs2.getString("course_name");
                seatCapacity = rs2.getInt("seat_capacity");
                prereqId     = rs2.getString("prerequisite");
            } else {
                System.out.println("Course ID not found.");
                return;
            }

            // Load all enrolled courses for this student into a Set (duplicate check + prereq check)
            PreparedStatement fetchEnrolled = conn.prepareStatement(
                "SELECT crs_id FROM enrollments WHERE std_id = ?");
            fetchEnrolled.setString(1, studentId);
            Set<String> enrolledSet = new HashSet<>();
            var rs3 = fetchEnrolled.executeQuery();
            while (rs3.next()) {
                enrolledSet.add(rs3.getString("crs_id"));
            }

            // Duplicate check using Set
            if (enrolledSet.contains(courseId)) {
                System.out.println("Already enrolled in this course.");
                return;
            }

            // Prerequisite check using Set
            if (prereqId != null && !prereqId.isEmpty() && !enrolledSet.contains(prereqId)) {
                System.out.println("Prerequisite not completed. Enroll in Course ID: " + prereqId + " first.");
                return;
            }

            // Seat availability check using COUNT(*)
            PreparedStatement countSeats = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE crs_id = ?");
            countSeats.setString(1, courseId);
            int filledSeats = 0;
            var rs4 = countSeats.executeQuery();
            if (rs4.next()) filledSeats = rs4.getInt(1);

            if (filledSeats >= seatCapacity) {
                System.out.println("No seats available for " + courseName + ". Capacity: " + seatCapacity);
                return;
            }

            // All checks passed — enroll the student
            PreparedStatement enroll = conn.prepareStatement(
                "INSERT INTO enrollments (std_id, crs_id) VALUES (?, ?)");
            enroll.setString(1, studentId);
            enroll.setString(2, courseId);
            enroll.executeUpdate();

            System.out.println("Successfully enrolled in: " + courseName);
            System.out.println("Seats filled: " + (filledSeats + 1) + "/" + seatCapacity);

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("Config file error: " + e.getMessage());
        }
    }  // FIX 1: Added missing closing brace for registerCourse() method

    
    // MENU 3: De-register from a Course
    
    public static void deregisterCourse(Scanner sc) {
        System.out.print("Enter Student ID: ");
        String studentId = sc.nextLine().trim();

        System.out.print("Enter Course ID to deregister: ");
        String courseId = sc.nextLine().trim();

        try (Connection conn = getConnection()) {

            // Check if enrollment exists using COUNT(*)
            PreparedStatement checkEnroll = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE std_id = ? AND crs_id = ?");
            checkEnroll.setString(1, studentId);
            checkEnroll.setString(2, courseId);
            int count = 0;
            var rs = checkEnroll.executeQuery();
            if (rs.next()) count = rs.getInt(1);

            if (count == 0) {
                System.out.println("No enrollment found for this student and course.");
                return;
            }

            
            PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM enrollments WHERE std_id = ? AND crs_id = ?");
            delete.setString(1, studentId);
            delete.setString(2, courseId);
            delete.executeUpdate();

            System.out.println("Successfully deregistered from the course.");

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("Config file error: " + e.getMessage());
        }
    }  


    // MENU 4: Print Student Details to a .txt file

    public static void printStudentDetails(Scanner sc) {
        System.out.print("Enter Student ID: ");
        String studentId = sc.nextLine().trim();

        try (Connection conn = getConnection()) {

            // Fetch student details first; if absent, report the error and stop
            PreparedStatement fetchStudent = conn.prepareStatement(
                "SELECT student_name, department, semester FROM students WHERE student_id = ?");
            fetchStudent.setString(1, studentId);
            var rs1 = fetchStudent.executeQuery();

            if (!rs1.next()) {
                System.out.println("Error: Student ID " + studentId + " doesn't exist.");
                return;
            }

            String studentName = rs1.getString("student_name");
            String department  = rs1.getString("department");
            int semester        = rs1.getInt("semester");

            // Fetch enrolled course details via a join with the courses table
            PreparedStatement fetchCourses = conn.prepareStatement(
                "SELECT c.course_id, c.course_name FROM enrollments e " +
                "JOIN courses c ON e.crs_id = c.course_id WHERE e.std_id = ?");
            fetchCourses.setString(1, studentId);
            var rs2 = fetchCourses.executeQuery();

            List<String> courseLines = new ArrayList<>();
            while (rs2.next()) {
                courseLines.add(rs2.getString("course_id") + " - " + rs2.getString("course_name"));
            }

            // Write everything to a .txt file named after the student ID
            String fileName = "Student_" + studentId + "_Details.txt";

            try (PrintWriter writer = new PrintWriter(new FileWriter(fileName))) {
                writer.println("===== Student Details =====");
                writer.println("Student ID   : " + studentId);
                writer.println("Name         : " + studentName);
                writer.println("Department   : " + department);
                writer.println("Semester     : " + semester);
                writer.println();
                writer.println("===== Enrolled Courses =====");

                if (courseLines.isEmpty()) {
                    writer.println("No courses enrolled.");
                } else {
                    for (String line : courseLines) {
                        writer.println(line);
                    }
                }
            }

            System.out.println("Student details written to file: " + fileName);

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("File error: " + e.getMessage());
        }
    }

}