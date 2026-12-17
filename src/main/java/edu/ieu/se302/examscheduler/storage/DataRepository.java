package edu.ieu.se302.examscheduler.storage;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduleStatus;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Saves and loads all data of the application in the SQLite file exam_scheduler.db (FR 27).
 * It is the only class that uses the database (NFR 10: nothing leaves the computer).
 *
 * <p>The tables are described in Section 7 of the design document and created from schema.sql.
 * Every save is one transaction, so closing the application in the middle of a save does
 * not damage or lose the data that was saved before (NFR 9).
 *
 * <p>{@link #saveData} replaces the data of one file type: records that are in the list are added or
 * updated (their database keys stay the same, FR 3) and records that are not in the list are removed,
 * together with the rows that belong to them (for example the enrolments of a removed student).
 */
public class DataRepository implements AutoCloseable {

    private static final String SCHEMA_RESOURCE = "schema.sql";

    private final Connection connection;

    /**
     * Opens exam_scheduler.db in the folder ExamScheduler of the user's home folder (FR 27). The program
     * folder is not used, because an installed program cannot write there on Windows (NFR 2, 3).
     */
    public DataRepository() {
        this(defaultFile());
    }

    /** The database file of the user; a database left in the working folder by an older version is copied there. */
    public static Path defaultFile() {
        Path file = Path.of(System.getProperty("user.home"), "ExamScheduler", "exam_scheduler.db");
        Path old = Path.of("exam_scheduler.db").toAbsolutePath();
        if (!Files.exists(file) && Files.exists(old)) {
            try {
                Files.createDirectories(file.getParent());
                Files.copy(old, file);
            } catch (IOException e) {
                // the old data is not copied; a new database is created
            }
        }
        return file;
    }

    /** Opens the database file, and creates it with all tables if it does not exist yet. */
    public DataRepository(Path file) {
        try {
            Path absolute = file.toAbsolutePath();
            if (absolute.getParent() != null) {
                Files.createDirectories(absolute.getParent());
            }
            connection = DriverManager.getConnection("jdbc:sqlite:" + absolute);
            execute("PRAGMA foreign_keys = ON");
            createTables();
        } catch (IOException | SQLException e) {
            throw new StorageException("Cannot open the database file " + file + ": " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ loading data

    /**
     * Loads the saved data of one file type. The list holds {@link Student} objects for STUDENTS,
     * {@link Course} objects for COURSES, DURATIONS and ATTENDANCE (with their students), {@link Classroom}
     * objects for CLASSROOMS and {@link Invigilator} objects for INVIGILATORS. The list is empty if nothing
     * was saved yet.
     */
    public List<Object> loadCurrentData(FileType type) {
        return read(() -> {
            List<Object> result = new ArrayList<>();
            switch (type) {
                case STUDENTS -> result.addAll(loadPeople().students().values());
                case COURSES, DURATIONS, ATTENDANCE -> result.addAll(loadPeople().courses().values());
                case CLASSROOMS -> result.addAll(loadClassrooms().values());
                case INVIGILATORS -> result.addAll(loadInvigilators().values());
            }
            return result;
        });
    }

    // ------------------------------------------------------------------ saving data

    /**
     * Saves the data of one file type and replaces what was saved for this type before (FR 3, 27).
     * The list must hold the same classes that {@link #loadCurrentData} returns.
     * <ul>
     *   <li>COURSES: courses with duration, difficulty, required features and fixed time slot.</li>
     *   <li>STUDENTS: the student IDs.</li>
     *   <li>CLASSROOMS: classrooms with capacity, features and unavailable time slots.</li>
     *   <li>ATTENDANCE: the students of each course; all enrolments are replaced.</li>
     *   <li>DURATIONS: only the exam durations of the courses in the list are changed.</li>
     *   <li>INVIGILATORS: invigilators with their unavailable time slots.</li>
     * </ul>
     * A time slot of a course, a classroom or an invigilator must be in the saved exam period.
     *
     * @throws StorageException if the data cannot be saved; then nothing is changed
     */
    public void saveData(FileType type, List<Object> data) {
        write(() -> {
            switch (type) {
                case COURSES -> saveCourses(cast(data, Course.class));
                case STUDENTS -> saveStudents(cast(data, Student.class));
                case CLASSROOMS -> saveClassrooms(cast(data, Classroom.class));
                case ATTENDANCE -> saveAttendance(cast(data, Course.class));
                case DURATIONS -> saveDurations(cast(data, Course.class));
                case INVIGILATORS -> saveInvigilators(cast(data, Invigilator.class));
            }
        });
    }

    // ------------------------------------------------------------------ exam period

    /** Loads the exam period, or returns null if none was saved yet (FR 4). */
    public ExamPeriod loadExamPeriod() {
        return read(() -> {
            Integer periodId = firstInt("SELECT period_id FROM exam_period ORDER BY period_id LIMIT 1");
            if (periodId == null) {
                return null;
            }
            ExamPeriod period = select(
                    "SELECT start_date, end_date, default_exam_duration, changeover_minutes, "
                            + "students_per_invigilator, invigilator_break_minutes, max_duties_per_day "
                            + "FROM exam_period WHERE period_id = ?",
                    rs -> {
                        ExamPeriod p = new ExamPeriod(LocalDate.parse(rs.getString(1)), LocalDate.parse(rs.getString(2)));
                        p.setDefaultExamDuration(rs.getInt(3));
                        p.setChangeoverTime(rs.getInt(4));
                        p.setStudentsPerInvigilator(rs.getInt(5));
                        p.setInvigilatorBreak(rs.getInt(6));
                        p.setMaxDutiesPerDay(rs.getInt(7));
                        return p;
                    }, periodId).get(0);
            for (String day : select("SELECT excluded_date FROM excluded_day WHERE period_id = ? ORDER BY excluded_date",
                    rs -> rs.getString(1), periodId)) {
                period.addDayWithoutExams(LocalDate.parse(day));
            }
            // The time slots of one day are the same on every exam day, so one row per slot number is enough.
            for (LocalTime[] slot : select(
                    "SELECT DISTINCT slot_number, start_time, end_time FROM time_slot WHERE period_id = ? ORDER BY slot_number",
                    rs -> new LocalTime[] {LocalTime.parse(rs.getString(2)), LocalTime.parse(rs.getString(3))}, periodId)) {
                period.addDailySlot(slot[0], slot[1]);
            }
            // Weekends are only in the saved time slots if the user allowed exams on weekends.
            boolean weekendSlot = false;
            for (String date : select("SELECT exam_date FROM time_slot WHERE period_id = ?", rs -> rs.getString(1), periodId)) {
                DayOfWeek day = LocalDate.parse(date).getDayOfWeek();
                weekendSlot |= day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
            }
            period.setExcludeWeekends(!weekendSlot);
            return period;
        });
    }

    /**
     * Saves the exam period with its days without exams and its time slots (FR 4, 27).
     * Only one exam period is kept. A time slot that stays in the period keeps its database key, so the courses
     * fixed to it, the unavailable classrooms and the scheduled exams stay connected to it. A time slot that is
     * removed also removes its scheduled exams and unavailable times and the fixing of courses to it.
     */
    public void saveExamPeriod(ExamPeriod p) {
        write(() -> {
            Integer periodId = firstInt("SELECT period_id FROM exam_period ORDER BY period_id LIMIT 1");
            if (periodId == null) {
                update("INSERT INTO exam_period (start_date, end_date, default_exam_duration, changeover_minutes, "
                                + "students_per_invigilator, invigilator_break_minutes, max_duties_per_day) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                        p.getStartDate().toString(), p.getEndDate().toString(), p.getDefaultExamDuration(),
                        p.getChangeoverTime(), p.getStudentsPerInvigilator(), p.getInvigilatorBreak(),
                        p.getMaxDutiesPerDay());
                periodId = lastInsertId();
            } else {
                update("UPDATE exam_period SET start_date = ?, end_date = ?, default_exam_duration = ?, "
                                + "changeover_minutes = ?, students_per_invigilator = ?, invigilator_break_minutes = ?, "
                                + "max_duties_per_day = ? WHERE period_id = ?",
                        p.getStartDate().toString(), p.getEndDate().toString(), p.getDefaultExamDuration(),
                        p.getChangeoverTime(), p.getStudentsPerInvigilator(), p.getInvigilatorBreak(),
                        p.getMaxDutiesPerDay(), periodId);
            }

            update("DELETE FROM excluded_day WHERE period_id = ?", periodId);
            for (LocalDate day : p.getDaysWithoutExams()) {
                update("INSERT OR IGNORE INTO excluded_day (period_id, excluded_date) VALUES (?, ?)",
                        periodId, day.toString());
            }

            Set<String> keep = new HashSet<>();
            for (TimeSlot slot : p.getTimeSlots()) {
                keep.add(slot.getDate() + "#" + slot.getSlotNumber());
                update("INSERT INTO time_slot (period_id, exam_date, slot_number, start_time, end_time) "
                                + "VALUES (?, ?, ?, ?, ?) "
                                + "ON CONFLICT(period_id, exam_date, slot_number) DO UPDATE SET "
                                + "start_time = excluded.start_time, end_time = excluded.end_time",
                        periodId, slot.getDate().toString(), slot.getSlotNumber(),
                        slot.getStartTime().toString(), slot.getEndTime().toString());
            }
            for (Object[] row : select("SELECT slot_id, exam_date, slot_number FROM time_slot WHERE period_id = ?",
                    rs -> new Object[] {rs.getInt(1), rs.getString(2), rs.getInt(3)}, periodId)) {
                if (!keep.contains(row[1] + "#" + row[2])) {
                    update("DELETE FROM time_slot WHERE slot_id = ?", row[0]);
                }
            }
        });
    }

    // ------------------------------------------------------------------ exam schedule

    /**
     * Loads the saved exam schedule with its exams, classrooms, students and invigilators,
     * or returns null if no schedule was saved yet (FR 27).
     * The schedule uses its own Course, Student, Classroom and Invigilator objects.
     * A student who does not fit into a classroom any more (the capacity was made smaller after the
     * schedule was created) is not seated again; such a schedule is OUTDATED (FR 26).
     */
    public ExamSchedule loadExamSchedule() {
        return read(() -> {
            Object[] header = firstRow("SELECT schedule_id, status, created_at FROM exam_schedule "
                    + "ORDER BY schedule_id DESC LIMIT 1", rs -> new Object[] {rs.getInt(1), rs.getString(2), rs.getString(3)});
            if (header == null) {
                return null;
            }
            int scheduleId = (Integer) header[0];
            ExamSchedule schedule = new ExamSchedule(LocalDateTime.parse((String) header[2]),
                    ScheduleStatus.valueOf((String) header[1]));

            Map<Integer, TimeSlot> slots = loadSlots();
            People people = loadPeople();
            Map<String, Classroom> classroomsByName = loadClassrooms();
            Map<Integer, Classroom> classrooms = new HashMap<>();
            for (Object[] row : select("SELECT classroom_id, name FROM classroom", rs -> new Object[] {rs.getInt(1), rs.getString(2)})) {
                classrooms.put((Integer) row[0], classroomsByName.get((String) row[1]));
            }
            Map<String, Invigilator> invigilatorsByName = loadInvigilators();
            Map<Integer, Invigilator> invigilators = new HashMap<>();
            for (Object[] row : select("SELECT invigilator_id, name FROM invigilator", rs -> new Object[] {rs.getInt(1), rs.getString(2)})) {
                invigilators.put((Integer) row[0], invigilatorsByName.get((String) row[1]));
            }

            Map<Integer, ScheduledExam> exams = new LinkedHashMap<>();
            for (Object[] row : select("SELECT scheduled_exam_id, course_code, slot_id FROM scheduled_exam "
                    + "WHERE schedule_id = ? ORDER BY scheduled_exam_id",
                    rs -> new Object[] {rs.getInt(1), rs.getString(2), rs.getInt(3)}, scheduleId)) {
                ScheduledExam exam = new ScheduledExam(people.courses().get((String) row[1]), slots.get((Integer) row[2]));
                exams.put((Integer) row[0], exam);
                schedule.addExam(exam);
            }

            Map<Integer, ClassroomAllocation> allocations = new LinkedHashMap<>();
            for (Object[] row : select("SELECT a.allocation_id, a.scheduled_exam_id, a.classroom_id "
                    + "FROM classroom_allocation a JOIN scheduled_exam e ON e.scheduled_exam_id = a.scheduled_exam_id "
                    + "WHERE e.schedule_id = ? ORDER BY a.allocation_id",
                    rs -> new Object[] {rs.getInt(1), rs.getInt(2), rs.getInt(3)}, scheduleId)) {
                ClassroomAllocation allocation = new ClassroomAllocation(classrooms.get((Integer) row[2]));
                allocations.put((Integer) row[0], allocation);
                exams.get((Integer) row[1]).addAllocation(allocation);
            }
            for (Object[] row : select("SELECT s.allocation_id, s.student_id FROM allocation_student s "
                    + "JOIN classroom_allocation a ON a.allocation_id = s.allocation_id "
                    + "JOIN scheduled_exam e ON e.scheduled_exam_id = a.scheduled_exam_id "
                    + "WHERE e.schedule_id = ? ORDER BY s.allocation_id, s.student_id",
                    rs -> new Object[] {rs.getInt(1), rs.getString(2)}, scheduleId)) {
                ClassroomAllocation allocation = allocations.get((Integer) row[0]);
                if (!allocation.isFull()) {
                    allocation.addStudent(people.students().get((String) row[1]));
                }
            }
            Map<Integer, List<Invigilator>> supervisors = new HashMap<>();
            for (Object[] row : select("SELECT i.allocation_id, i.invigilator_id FROM allocation_invigilator i "
                    + "JOIN classroom_allocation a ON a.allocation_id = i.allocation_id "
                    + "JOIN scheduled_exam e ON e.scheduled_exam_id = a.scheduled_exam_id "
                    + "WHERE e.schedule_id = ? ORDER BY i.allocation_id, i.invigilator_id",
                    rs -> new Object[] {rs.getInt(1), rs.getInt(2)}, scheduleId)) {
                supervisors.computeIfAbsent((Integer) row[0], k -> new ArrayList<>()).add(invigilators.get((Integer) row[1]));
            }
            supervisors.forEach((id, list) -> allocations.get(id).setInvigilators(list));
            return schedule;
        });
    }

    /**
     * Saves the exam schedule with its status, exams, classrooms, students and invigilators (FR 27).
     * Only the current schedule is kept: the schedule that was saved before is replaced. The exam period, the
     * courses, students, classrooms and invigilators of the schedule must be saved before.
     */
    public void saveSchedule(ExamSchedule s) {
        write(() -> {
            Integer periodId = firstInt("SELECT period_id FROM exam_period ORDER BY period_id LIMIT 1");
            if (periodId == null) {
                throw new StorageException("The exam period must be saved before a schedule can be saved");
            }
            Set<String> courses = new HashSet<>(select("SELECT course_code FROM course", rs -> rs.getString(1)));
            Set<String> students = new HashSet<>(select("SELECT student_id FROM student", rs -> rs.getString(1)));
            Map<String, Integer> classrooms = idsByName("SELECT classroom_id, name FROM classroom");
            Map<String, Integer> invigilators = idsByName("SELECT invigilator_id, name FROM invigilator");

            update("DELETE FROM exam_schedule");
            update("INSERT INTO exam_schedule (period_id, status, created_at) VALUES (?, ?, ?)",
                    periodId, s.getStatus().name(), s.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).toString());
            int scheduleId = lastInsertId();

            for (ScheduledExam exam : s.getExams()) {
                String code = exam.getCourse().getCode();
                require(courses.contains(code), "The course of a scheduled exam is not saved: " + code);
                update("INSERT INTO scheduled_exam (schedule_id, course_code, slot_id) VALUES (?, ?, ?)",
                        scheduleId, code, requireSlotId(exam.getTimeSlot()));
                int examId = lastInsertId();
                for (ClassroomAllocation allocation : exam.getAllocations()) {
                    String roomName = allocation.getClassroom().getName();
                    require(classrooms.containsKey(roomName), "The classroom of a scheduled exam is not saved: " + roomName);
                    update("INSERT INTO classroom_allocation (scheduled_exam_id, classroom_id) VALUES (?, ?)",
                            examId, classrooms.get(roomName));
                    int allocationId = lastInsertId();
                    for (Student student : allocation.getStudents()) {
                        require(students.contains(student.getId()), "The student of a scheduled exam is not saved: " + student.getId());
                        update("INSERT OR IGNORE INTO allocation_student (allocation_id, student_id) VALUES (?, ?)",
                                allocationId, student.getId());
                    }
                    for (Invigilator invigilator : allocation.getInvigilators()) {
                        require(invigilators.containsKey(invigilator.getName()),
                                "The invigilator of a scheduled exam is not saved: " + invigilator.getName());
                        update("INSERT OR IGNORE INTO allocation_invigilator (allocation_id, invigilator_id) VALUES (?, ?)",
                                allocationId, invigilators.get(invigilator.getName()));
                    }
                }
            }
        });
    }

    /** Closes the database file. */
    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new StorageException("Cannot close the database: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ saving one file type

    private void saveStudents(List<Student> students) throws SQLException {
        Set<String> keep = new HashSet<>();
        for (Student student : students) {
            keep.add(student.getId());
            update("INSERT OR IGNORE INTO student (student_id) VALUES (?)", student.getId());
        }
        for (String id : select("SELECT student_id FROM student", rs -> rs.getString(1))) {
            if (!keep.contains(id)) {
                update("DELETE FROM student WHERE student_id = ?", id);
            }
        }
    }

    private void saveCourses(List<Course> courses) throws SQLException {
        Set<String> keep = new HashSet<>();
        for (Course course : courses) {
            keep.add(course.getCode());
            Integer fixedSlot = course.getFixedTimeSlot() == null ? null : requireSlotId(course.getFixedTimeSlot());
            update("INSERT INTO course (course_code, exam_duration, difficulty_level, fixed_slot_id) VALUES (?, ?, ?, ?) "
                            + "ON CONFLICT(course_code) DO UPDATE SET exam_duration = excluded.exam_duration, "
                            + "difficulty_level = excluded.difficulty_level, fixed_slot_id = excluded.fixed_slot_id",
                    course.getCode(), course.getExamDuration(), course.getDifficultyLevel(), fixedSlot);
            update("DELETE FROM course_required_feature WHERE course_code = ?", course.getCode());
            for (String feature : course.getRequiredFeatures()) {
                update("INSERT OR IGNORE INTO course_required_feature (course_code, feature_name) VALUES (?, ?)",
                        course.getCode(), feature);
            }
        }
        for (String code : select("SELECT course_code FROM course", rs -> rs.getString(1))) {
            if (!keep.contains(code)) {
                update("DELETE FROM course WHERE course_code = ?", code);
            }
        }
    }

    private void saveDurations(List<Course> courses) throws SQLException {
        for (Course course : courses) {
            int changed = update("UPDATE course SET exam_duration = ? WHERE course_code = ?",
                    course.getExamDuration(), course.getCode());
            require(changed == 1, "The course is not saved, so its exam duration cannot be saved: " + course.getCode());
        }
    }

    private void saveAttendance(List<Course> courses) throws SQLException {
        update("DELETE FROM enrollment");
        for (Course course : courses) {
            for (Student student : course.getStudents()) {
                update("INSERT OR IGNORE INTO enrollment (course_code, student_id) VALUES (?, ?)",
                        course.getCode(), student.getId());
            }
        }
    }

    private void saveClassrooms(List<Classroom> classrooms) throws SQLException {
        Set<String> keep = new HashSet<>();
        for (Classroom classroom : classrooms) {
            keep.add(classroom.getName());
            update("INSERT INTO classroom (name, capacity) VALUES (?, ?) "
                            + "ON CONFLICT(name) DO UPDATE SET capacity = excluded.capacity",
                    classroom.getName(), classroom.getCapacity());
            int id = firstInt("SELECT classroom_id FROM classroom WHERE name = ?", classroom.getName());
            update("DELETE FROM classroom_feature WHERE classroom_id = ?", id);
            for (String feature : classroom.getFeatures()) {
                update("INSERT OR IGNORE INTO classroom_feature (classroom_id, feature_name) VALUES (?, ?)", id, feature);
            }
            update("DELETE FROM classroom_unavailability WHERE classroom_id = ?", id);
            for (TimeSlot slot : classroom.getUnavailableTimeSlots()) {
                update("INSERT OR IGNORE INTO classroom_unavailability (classroom_id, slot_id) VALUES (?, ?)",
                        id, requireSlotId(slot));
            }
        }
        for (String name : select("SELECT name FROM classroom", rs -> rs.getString(1))) {
            if (!keep.contains(name)) {
                update("DELETE FROM classroom WHERE name = ?", name);
            }
        }
    }

    private void saveInvigilators(List<Invigilator> invigilators) throws SQLException {
        Set<String> keep = new HashSet<>();
        for (Invigilator invigilator : invigilators) {
            keep.add(invigilator.getName());
            update("INSERT OR IGNORE INTO invigilator (name) VALUES (?)", invigilator.getName());
            int id = firstInt("SELECT invigilator_id FROM invigilator WHERE name = ?", invigilator.getName());
            update("DELETE FROM invigilator_unavailability WHERE invigilator_id = ?", id);
            for (TimeSlot slot : invigilator.getUnavailableTimeSlots()) {
                update("INSERT OR IGNORE INTO invigilator_unavailability (invigilator_id, slot_id) VALUES (?, ?)",
                        id, requireSlotId(slot));
            }
        }
        for (String name : select("SELECT name FROM invigilator", rs -> rs.getString(1))) {
            if (!keep.contains(name)) {
                update("DELETE FROM invigilator WHERE name = ?", name);
            }
        }
    }

    // ------------------------------------------------------------------ loading the model objects

    /** The students and courses of the database; every student knows his or her courses. */
    private record People(Map<String, Student> students, Map<String, Course> courses) {
    }

    private People loadPeople() throws SQLException {
        Map<Integer, TimeSlot> slots = loadSlots();
        Map<String, Student> students = new LinkedHashMap<>();
        for (String id : select("SELECT student_id FROM student ORDER BY student_id", rs -> rs.getString(1))) {
            students.put(id, new Student(id));
        }
        Map<String, Course> courses = new LinkedHashMap<>();
        for (Object[] row : select("SELECT course_code, exam_duration, difficulty_level, fixed_slot_id "
                + "FROM course ORDER BY course_code",
                rs -> new Object[] {rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getObject(4)})) {
            Course course = new Course((String) row[0], (Integer) row[1]);
            course.setDifficultyLevel((Integer) row[2]);
            if (row[3] != null) {
                course.setFixedTimeSlot(slots.get(((Number) row[3]).intValue()));
            }
            courses.put(course.getCode(), course);
        }
        for (String[] row : select("SELECT course_code, feature_name FROM course_required_feature "
                + "ORDER BY course_code, feature_name", rs -> new String[] {rs.getString(1), rs.getString(2)})) {
            courses.get(row[0]).addRequiredFeature(row[1]);
        }
        for (String[] row : select("SELECT course_code, student_id FROM enrollment ORDER BY course_code, student_id",
                rs -> new String[] {rs.getString(1), rs.getString(2)})) {
            courses.get(row[0]).addStudent(students.get(row[1]));
        }
        return new People(students, courses);
    }

    private Map<String, Classroom> loadClassrooms() throws SQLException {
        Map<Integer, TimeSlot> slots = loadSlots();
        Map<Integer, Classroom> byId = new LinkedHashMap<>();
        Map<String, Classroom> byName = new LinkedHashMap<>();
        for (Object[] row : select("SELECT classroom_id, name, capacity FROM classroom ORDER BY name",
                rs -> new Object[] {rs.getInt(1), rs.getString(2), rs.getInt(3)})) {
            Classroom classroom = new Classroom((String) row[1], (Integer) row[2]);
            byId.put((Integer) row[0], classroom);
            byName.put(classroom.getName(), classroom);
        }
        for (Object[] row : select("SELECT classroom_id, feature_name FROM classroom_feature ORDER BY classroom_id, feature_name",
                rs -> new Object[] {rs.getInt(1), rs.getString(2)})) {
            byId.get((Integer) row[0]).addFeature((String) row[1]);
        }
        for (Object[] row : select("SELECT classroom_id, slot_id FROM classroom_unavailability ORDER BY classroom_id, slot_id",
                rs -> new Object[] {rs.getInt(1), rs.getInt(2)})) {
            byId.get((Integer) row[0]).addUnavailableTimeSlot(slots.get((Integer) row[1]));
        }
        return byName;
    }

    private Map<String, Invigilator> loadInvigilators() throws SQLException {
        Map<Integer, TimeSlot> slots = loadSlots();
        Map<Integer, Invigilator> byId = new LinkedHashMap<>();
        Map<String, Invigilator> byName = new LinkedHashMap<>();
        for (Object[] row : select("SELECT invigilator_id, name FROM invigilator ORDER BY name",
                rs -> new Object[] {rs.getInt(1), rs.getString(2)})) {
            Invigilator invigilator = new Invigilator((String) row[1]);
            byId.put((Integer) row[0], invigilator);
            byName.put(invigilator.getName(), invigilator);
        }
        for (Object[] row : select("SELECT invigilator_id, slot_id FROM invigilator_unavailability ORDER BY invigilator_id, slot_id",
                rs -> new Object[] {rs.getInt(1), rs.getInt(2)})) {
            byId.get((Integer) row[0]).addUnavailableTimeSlot(slots.get((Integer) row[1]));
        }
        return byName;
    }

    /** All saved time slots by their database key. */
    private Map<Integer, TimeSlot> loadSlots() throws SQLException {
        Map<Integer, TimeSlot> slots = new LinkedHashMap<>();
        for (Object[] row : select("SELECT slot_id, exam_date, slot_number, start_time, end_time FROM time_slot "
                + "ORDER BY exam_date, slot_number",
                rs -> new Object[] {rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4), rs.getString(5)})) {
            slots.put((Integer) row[0], new TimeSlot(LocalDate.parse((String) row[1]), (Integer) row[2],
                    LocalTime.parse((String) row[3]), LocalTime.parse((String) row[4])));
        }
        return slots;
    }

    // ------------------------------------------------------------------ helpers

    private int requireSlotId(TimeSlot slot) throws SQLException {
        Integer id = firstInt("SELECT slot_id FROM time_slot WHERE exam_date = ? AND slot_number = ?",
                slot.getDate().toString(), slot.getSlotNumber());
        require(id != null, "The time slot is not in the saved exam period (save the exam period first): " + slot);
        return id;
    }

    private Map<String, Integer> idsByName(String sql) throws SQLException {
        Map<String, Integer> ids = new HashMap<>();
        for (Object[] row : select(sql, rs -> new Object[] {rs.getInt(1), rs.getString(2)})) {
            ids.put((String) row[1], (Integer) row[0]);
        }
        return ids;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new StorageException(message);
        }
    }

    private static <T> List<T> cast(List<Object> data, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Object item : data) {
            if (!type.isInstance(item)) {
                throw new IllegalArgumentException("Expected " + type.getSimpleName() + " objects but found "
                        + (item == null ? "null" : item.getClass().getSimpleName()));
            }
            result.add(type.cast(item));
        }
        return result;
    }

    private void createTables() throws IOException, SQLException {
        String script;
        try (InputStream in = DataRepository.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IOException("The resource " + SCHEMA_RESOURCE + " is missing");
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        StringBuilder withoutComments = new StringBuilder();
        for (String line : script.split("\\R")) {
            if (!line.strip().startsWith("--")) {
                withoutComments.append(line).append('\n');
            }
        }
        for (String statement : withoutComments.toString().split(";")) {
            if (!statement.isBlank()) {
                execute(statement);
            }
        }
    }

    // ------------------------------------------------------------------ JDBC helpers

    private interface SqlWork {
        void run() throws SQLException;
    }

    private interface SqlSupplier<T> {
        T get() throws SQLException;
    }

    private interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    /** Runs the work in one transaction: all changes are saved together or none of them (NFR 9). */
    private void write(SqlWork work) {
        try {
            connection.setAutoCommit(false);
            try {
                work.run();
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new StorageException("Cannot save the data: " + e.getMessage(), e);
        }
    }

    private <T> T read(SqlSupplier<T> work) {
        try {
            return work.get();
        } catch (SQLException e) {
            throw new StorageException("Cannot load the data: " + e.getMessage(), e);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private int update(String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            return statement.executeUpdate();
        }
    }

    private <T> List<T> select(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet rs = statement.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
                return rows;
            }
        }
    }

    private <T> T firstRow(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> rows = select(sql, mapper, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Integer firstInt(String sql, Object... params) throws SQLException {
        return firstRow(sql, rs -> rs.getInt(1), params);
    }

    private int lastInsertId() throws SQLException {
        return firstInt("SELECT last_insert_rowid()");
    }

    private static void bind(PreparedStatement statement, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value == null) {
                statement.setNull(i + 1, Types.NULL);
            } else if (value instanceof Integer number) {
                statement.setInt(i + 1, number);
            } else {
                statement.setString(i + 1, value.toString());
            }
        }
    }
}
