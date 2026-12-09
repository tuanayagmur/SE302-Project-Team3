package edu.ieu.se302.examscheduler.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataRepositoryTest {

    @TempDir
    Path folder;

    private Path dbFile;
    private DataRepository repository;

    @BeforeEach
    void openDatabase() {
        dbFile = folder.resolve("test.db");
        repository = new DataRepository(dbFile);
    }

    @AfterEach
    void closeDatabase() {
        repository.close();
    }

    // 11.01.2027 is a Monday, 17.01.2027 is a Sunday
    private ExamPeriod period() {
        ExamPeriod p = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 17));
        p.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        p.addDailySlot(LocalTime.of(11, 30), LocalTime.of(13, 30));
        return p;
    }

    private DataRepository reopen() {
        repository.close();
        repository = new DataRepository(dbFile);
        return repository;
    }

    private static List<Object> list(Object... items) {
        return new ArrayList<>(List.of(items));
    }

    private static List<String> codesOf(List<Object> courses) {
        List<String> codes = new ArrayList<>();
        courses.forEach(c -> codes.add(((Course) c).getCode()));
        return codes;
    }

    // ------------------------------------------------------------------ empty database

    @Test
    void newDatabaseIsEmpty() {
        for (FileType type : FileType.values()) {
            assertTrue(repository.loadCurrentData(type).isEmpty(), type + " should be empty");
        }
        assertNull(repository.loadExamPeriod());
        assertNull(repository.loadExamSchedule());
    }

    @Test
    void openingTheDatabaseTwiceKeepsTheData() {
        repository.saveData(FileType.STUDENTS, list(new Student("Std_ID_001")));
        assertEquals(1, reopen().loadCurrentData(FileType.STUDENTS).size());
    }

    // ------------------------------------------------------------------ exam period

    @Test
    void examPeriodIsSavedAndLoaded() {
        ExamPeriod p = period();
        p.addDayWithoutExams(LocalDate.of(2027, 1, 13));
        p.setDefaultExamDuration(90);
        p.setChangeoverTime(20);
        p.setStudentsPerInvigilator(25);
        p.setInvigilatorBreak(45);
        p.setMaxDutiesPerDay(2);
        repository.saveExamPeriod(p);

        ExamPeriod loaded = reopen().loadExamPeriod();
        assertNotNull(loaded);
        assertEquals(p.getStartDate(), loaded.getStartDate());
        assertEquals(p.getEndDate(), loaded.getEndDate());
        assertEquals(90, loaded.getDefaultExamDuration());
        assertEquals(20, loaded.getChangeoverTime());
        assertEquals(25, loaded.getStudentsPerInvigilator());
        assertEquals(45, loaded.getInvigilatorBreak());
        assertEquals(2, loaded.getMaxDutiesPerDay());
        assertEquals(List.of(LocalDate.of(2027, 1, 13)), loaded.getDaysWithoutExams());
        assertTrue(loaded.isExcludeWeekends());
        assertEquals(p.getTimeSlots(), loaded.getTimeSlots());
        assertEquals(4 * 2, loaded.getTimeSlots().size());
    }

    @Test
    void examPeriodWithWeekendsIsLoadedWithWeekends() {
        ExamPeriod p = period();
        p.setExcludeWeekends(false);
        repository.saveExamPeriod(p);

        ExamPeriod loaded = reopen().loadExamPeriod();
        assertFalse(loaded.isExcludeWeekends());
        assertEquals(7 * 2, loaded.getTimeSlots().size());
        assertEquals(p.getTimeSlots(), loaded.getTimeSlots());
    }

    @Test
    void savingTheExamPeriodAgainReplacesIt() {
        repository.saveExamPeriod(period());
        ExamPeriod shorter = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 12));
        shorter.addDailySlot(LocalTime.of(10, 0), LocalTime.of(12, 0));
        repository.saveExamPeriod(shorter);

        ExamPeriod loaded = reopen().loadExamPeriod();
        assertEquals(LocalDate.of(2027, 1, 12), loaded.getEndDate());
        assertEquals(shorter.getTimeSlots(), loaded.getTimeSlots());
        assertEquals(2, loaded.getTimeSlots().size());
    }

    @Test
    void removingATimeSlotRemovesTheFixingOfACourse() {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        TimeSlot keptSlot = p.getTimeSlots().get(0);
        TimeSlot lostSlot = p.getTimeSlots().get(p.getTimeSlots().size() - 1);

        Course kept = new Course("CourseCode_01", 90);
        kept.setFixedTimeSlot(keptSlot);
        Course lost = new Course("CourseCode_02", 90);
        lost.setFixedTimeSlot(lostSlot);
        repository.saveData(FileType.COURSES, list(kept, lost));

        ExamPeriod shorter = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 14));
        shorter.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        shorter.addDailySlot(LocalTime.of(11, 30), LocalTime.of(13, 30));
        repository.saveExamPeriod(shorter);

        List<Object> courses = reopen().loadCurrentData(FileType.COURSES);
        assertEquals(2, courses.size());
        assertEquals(keptSlot, ((Course) courses.get(0)).getFixedTimeSlot());
        assertNull(((Course) courses.get(1)).getFixedTimeSlot());
    }

    // ------------------------------------------------------------------ students, courses, attendance

    @Test
    void studentsAreSavedAndReplaced() {
        repository.saveData(FileType.STUDENTS, list(new Student("Std_ID_001"), new Student("Std_ID_002")));
        assertEquals(2, repository.loadCurrentData(FileType.STUDENTS).size());

        repository.saveData(FileType.STUDENTS, list(new Student("Std_ID_002"), new Student("Std_ID_003")));
        List<Object> loaded = reopen().loadCurrentData(FileType.STUDENTS);
        assertEquals(2, loaded.size());
        assertEquals("Std_ID_002", ((Student) loaded.get(0)).getId());
        assertEquals("Std_ID_003", ((Student) loaded.get(1)).getId());
    }

    @Test
    void coursesAreSavedWithDetails() {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        Course course = new Course("CourseCode_01", 90);
        course.setDifficultyLevel(3);
        course.addRequiredFeature("Computers");
        course.addRequiredFeature("Projector");
        course.setFixedTimeSlot(p.getTimeSlots().get(3));
        repository.saveData(FileType.COURSES, list(course, new Course("CourseCode_02", 60)));

        List<Object> loaded = reopen().loadCurrentData(FileType.COURSES);
        assertEquals(List.of("CourseCode_01", "CourseCode_02"), codesOf(loaded));
        Course first = (Course) loaded.get(0);
        assertEquals(90, first.getExamDuration());
        assertEquals(3, first.getDifficultyLevel());
        assertEquals(List.of("Computers", "Projector"), first.getRequiredFeatures());
        assertEquals(p.getTimeSlots().get(3), first.getFixedTimeSlot());
        Course second = (Course) loaded.get(1);
        assertEquals(1, second.getDifficultyLevel());
        assertNull(second.getFixedTimeSlot());
    }

    @Test
    void removedCourseLeavesNoAttendanceBehind() {
        Student s1 = new Student("Std_ID_001");
        Course c1 = new Course("CourseCode_01", 90);
        Course c2 = new Course("CourseCode_02", 90);
        c1.addStudent(s1);
        c2.addStudent(s1);
        repository.saveData(FileType.STUDENTS, list(s1));
        repository.saveData(FileType.COURSES, list(c1, c2));
        repository.saveData(FileType.ATTENDANCE, list(c1, c2));

        repository.saveData(FileType.COURSES, list(new Course("CourseCode_01", 90)));
        List<Object> courses = reopen().loadCurrentData(FileType.COURSES);
        assertEquals(List.of("CourseCode_01"), codesOf(courses));
        assertEquals(1, ((Course) courses.get(0)).getStudentCount());
    }

    @Test
    void courseKeepsItsAttendanceWhenTheCourseListIsSavedAgain() {
        Student s1 = new Student("Std_ID_001");
        Course c1 = new Course("CourseCode_01", 90);
        c1.addStudent(s1);
        repository.saveData(FileType.STUDENTS, list(s1));
        repository.saveData(FileType.COURSES, list(c1));
        repository.saveData(FileType.ATTENDANCE, list(c1));

        repository.saveData(FileType.COURSES, list(new Course("CourseCode_01", 100)));
        Course loaded = (Course) reopen().loadCurrentData(FileType.COURSES).get(0);
        assertEquals(100, loaded.getExamDuration());
        assertEquals(1, loaded.getStudentCount());
    }

    @Test
    void attendanceIsSavedAndLoadedWithStudents() {
        Student s1 = new Student("Std_ID_001");
        Student s2 = new Student("Std_ID_002");
        Course c1 = new Course("CourseCode_01", 90);
        Course c2 = new Course("CourseCode_02", 90);
        c1.addStudent(s1);
        c1.addStudent(s2);
        c2.addStudent(s2);
        repository.saveData(FileType.STUDENTS, list(s1, s2));
        repository.saveData(FileType.COURSES, list(c1, c2));
        repository.saveData(FileType.ATTENDANCE, list(c1, c2));

        List<Object> courses = reopen().loadCurrentData(FileType.ATTENDANCE);
        Course first = (Course) courses.get(0);
        Course second = (Course) courses.get(1);
        assertEquals(2, first.getStudentCount());
        assertEquals(1, second.getStudentCount());
        // the same student object is used by both courses
        Student shared = second.getStudents().get(0);
        assertEquals("Std_ID_002", shared.getId());
        assertEquals(2, shared.getCourses().size());
    }

    @Test
    void attendanceIsReplacedWhenSavedAgain() {
        Student s1 = new Student("Std_ID_001");
        Student s2 = new Student("Std_ID_002");
        Course c1 = new Course("CourseCode_01", 90);
        c1.addStudent(s1);
        c1.addStudent(s2);
        repository.saveData(FileType.STUDENTS, list(s1, s2));
        repository.saveData(FileType.COURSES, list(c1));
        repository.saveData(FileType.ATTENDANCE, list(c1));

        Course changed = new Course("CourseCode_01", 90);
        changed.addStudent(s2);
        repository.saveData(FileType.ATTENDANCE, list(changed));

        Course loaded = (Course) reopen().loadCurrentData(FileType.COURSES).get(0);
        assertEquals(1, loaded.getStudentCount());
        assertEquals("Std_ID_002", loaded.getStudents().get(0).getId());
    }

    @Test
    void attendanceOfAnUnknownStudentIsRejectedAndNothingChanges() {
        Student known = new Student("Std_ID_001");
        Course c1 = new Course("CourseCode_01", 90);
        c1.addStudent(known);
        repository.saveData(FileType.STUDENTS, list(known));
        repository.saveData(FileType.COURSES, list(c1));
        repository.saveData(FileType.ATTENDANCE, list(c1));

        Course bad = new Course("CourseCode_01", 90);
        bad.addStudent(new Student("Std_ID_999"));
        assertThrows(StorageException.class, () -> repository.saveData(FileType.ATTENDANCE, list(bad)));

        // the first attendance list is still there (NFR 9)
        Course loaded = (Course) repository.loadCurrentData(FileType.COURSES).get(0);
        assertEquals(1, loaded.getStudentCount());
        assertEquals("Std_ID_001", loaded.getStudents().get(0).getId());
    }

    @Test
    void durationsChangeOnlyTheListedCourses() {
        repository.saveData(FileType.COURSES, list(new Course("CourseCode_01", 90), new Course("CourseCode_02", 60)));
        repository.saveData(FileType.DURATIONS, list(new Course("CourseCode_02", 45)));

        List<Object> loaded = reopen().loadCurrentData(FileType.DURATIONS);
        assertEquals(2, loaded.size());
        assertEquals(90, ((Course) loaded.get(0)).getExamDuration());
        assertEquals(45, ((Course) loaded.get(1)).getExamDuration());
    }

    @Test
    void durationOfAnUnknownCourseIsRejected() {
        repository.saveData(FileType.COURSES, list(new Course("CourseCode_01", 90)));
        assertThrows(StorageException.class,
                () -> repository.saveData(FileType.DURATIONS, list(new Course("CourseCode_01", 30), new Course("CourseCode_99", 30))));
        assertEquals(90, ((Course) repository.loadCurrentData(FileType.COURSES).get(0)).getExamDuration());
    }

    // ------------------------------------------------------------------ classrooms, invigilators

    @Test
    void classroomsAreSavedWithFeaturesAndUnavailableTimes() {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        Classroom room = new Classroom("Classroom_01", 40);
        room.addFeature("Computers");
        room.addUnavailableTimeSlot(p.getTimeSlots().get(0));
        room.addUnavailableTimeSlot(p.getTimeSlots().get(5));
        repository.saveData(FileType.CLASSROOMS, list(room, new Classroom("Classroom_02", 100)));

        List<Object> loaded = reopen().loadCurrentData(FileType.CLASSROOMS);
        assertEquals(2, loaded.size());
        Classroom first = (Classroom) loaded.get(0);
        assertEquals("Classroom_01", first.getName());
        assertEquals(40, first.getCapacity());
        assertEquals(List.of("Computers"), first.getFeatures());
        assertEquals(List.of(p.getTimeSlots().get(0), p.getTimeSlots().get(5)), first.getUnavailableTimeSlots());
        Classroom second = (Classroom) loaded.get(1);
        assertEquals(100, second.getCapacity());
        assertTrue(second.getFeatures().isEmpty());
    }

    @Test
    void classroomsAreReplacedWhenSavedAgain() {
        repository.saveData(FileType.CLASSROOMS, list(new Classroom("Classroom_01", 40), new Classroom("Classroom_02", 50)));
        repository.saveData(FileType.CLASSROOMS, list(new Classroom("Classroom_02", 60), new Classroom("Classroom_03", 30)));

        List<Object> loaded = reopen().loadCurrentData(FileType.CLASSROOMS);
        assertEquals(2, loaded.size());
        assertEquals("Classroom_02", ((Classroom) loaded.get(0)).getName());
        assertEquals(60, ((Classroom) loaded.get(0)).getCapacity());
        assertEquals("Classroom_03", ((Classroom) loaded.get(1)).getName());
    }

    @Test
    void unavailableTimeOutsideTheExamPeriodIsRejected() {
        Classroom room = new Classroom("Classroom_01", 40);
        room.addUnavailableTimeSlot(new TimeSlot(LocalDate.of(2027, 1, 11), 1, LocalTime.of(9, 0), LocalTime.of(11, 0)));
        assertThrows(StorageException.class, () -> repository.saveData(FileType.CLASSROOMS, list(room)));
        assertTrue(repository.loadCurrentData(FileType.CLASSROOMS).isEmpty());
    }

    @Test
    void invigilatorsAreSavedWithUnavailableTimes() {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        Invigilator invigilator = new Invigilator("Ayse Yilmaz");
        invigilator.addUnavailableTimeSlot(p.getTimeSlots().get(2));
        repository.saveData(FileType.INVIGILATORS, list(invigilator, new Invigilator("Mehmet Kaya")));

        List<Object> loaded = reopen().loadCurrentData(FileType.INVIGILATORS);
        assertEquals(2, loaded.size());
        Invigilator first = (Invigilator) loaded.get(0);
        assertEquals("Ayse Yilmaz", first.getName());
        assertEquals(List.of(p.getTimeSlots().get(2)), first.getUnavailableTimeSlots());
        assertTrue(((Invigilator) loaded.get(1)).getUnavailableTimeSlots().isEmpty());

        repository.saveData(FileType.INVIGILATORS, list(new Invigilator("Mehmet Kaya")));
        assertEquals(1, repository.loadCurrentData(FileType.INVIGILATORS).size());
    }

    // ------------------------------------------------------------------ exam schedule

    /** Saves period, data and a schedule with one exam in two classrooms. */
    private ExamSchedule saveExampleSchedule(ScheduleStatus status) {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        Student s1 = new Student("Std_ID_001");
        Student s2 = new Student("Std_ID_002");
        Course c1 = new Course("CourseCode_01", 90);
        c1.addStudent(s1);
        c1.addStudent(s2);
        Classroom big = new Classroom("Classroom_01", 40);
        Classroom small = new Classroom("Classroom_02", 1);
        Invigilator invigilator = new Invigilator("Ayse Yilmaz");
        repository.saveData(FileType.STUDENTS, list(s1, s2));
        repository.saveData(FileType.COURSES, list(c1));
        repository.saveData(FileType.ATTENDANCE, list(c1));
        repository.saveData(FileType.CLASSROOMS, list(big, small));
        repository.saveData(FileType.INVIGILATORS, list(invigilator));

        ExamSchedule schedule = new ExamSchedule(java.time.LocalDateTime.of(2027, 1, 5, 14, 30, 15), status);
        ScheduledExam exam = new ScheduledExam(c1, p.getTimeSlots().get(4));
        ClassroomAllocation a1 = new ClassroomAllocation(big);
        a1.addStudent(s1);
        a1.setInvigilators(List.of(invigilator));
        ClassroomAllocation a2 = new ClassroomAllocation(small);
        a2.addStudent(s2);
        exam.addAllocation(a1);
        exam.addAllocation(a2);
        schedule.addExam(exam);
        repository.saveSchedule(schedule);
        return schedule;
    }

    @Test
    void examScheduleIsSavedAndLoaded() {
        ExamSchedule saved = saveExampleSchedule(ScheduleStatus.VALID);

        ExamSchedule loaded = reopen().loadExamSchedule();
        assertNotNull(loaded);
        assertEquals(ScheduleStatus.VALID, loaded.getStatus());
        assertEquals(saved.getCreatedAt(), loaded.getCreatedAt());
        assertEquals(1, loaded.getExams().size());

        ScheduledExam exam = loaded.getExams().get(0);
        assertEquals("CourseCode_01", exam.getCourse().getCode());
        assertEquals(90, exam.getCourse().getExamDuration());
        assertEquals(saved.getExams().get(0).getTimeSlot(), exam.getTimeSlot());
        assertEquals(2, exam.getAllocations().size());

        ClassroomAllocation first = exam.getAllocations().get(0);
        assertEquals("Classroom_01", first.getClassroom().getName());
        assertEquals(1, first.getStudentCount());
        assertEquals("Std_ID_001", first.getStudents().get(0).getId());
        assertEquals(1, first.getInvigilators().size());
        assertEquals("Ayse Yilmaz", first.getInvigilators().get(0).getName());

        ClassroomAllocation second = exam.getAllocations().get(1);
        assertEquals("Classroom_02", second.getClassroom().getName());
        assertEquals("Std_ID_002", second.getStudents().get(0).getId());
        assertTrue(second.getInvigilators().isEmpty());

        // the loaded objects belong together, so the exams of a student can be found
        Student student = exam.getCourse().getStudents().get(0);
        assertEquals(1, loaded.getExamsOf(student).size());
    }

    @Test
    void outdatedStatusIsSaved() {
        saveExampleSchedule(ScheduleStatus.OUTDATED);
        assertEquals(ScheduleStatus.OUTDATED, reopen().loadExamSchedule().getStatus());
    }

    @Test
    void savingAScheduleReplacesTheOldOne() {
        saveExampleSchedule(ScheduleStatus.VALID);
        repository.saveSchedule(new ExamSchedule());

        ExamSchedule loaded = reopen().loadExamSchedule();
        assertTrue(loaded.getExams().isEmpty());
    }

    @Test
    void scheduleCannotBeSavedWithoutExamPeriod() {
        assertThrows(StorageException.class, () -> repository.saveSchedule(new ExamSchedule()));
    }

    @Test
    void scheduleOfUnsavedCourseIsRejectedAndTheOldScheduleStays() {
        saveExampleSchedule(ScheduleStatus.VALID);
        ExamPeriod p = repository.loadExamPeriod();
        ExamSchedule bad = new ExamSchedule();
        bad.addExam(new ScheduledExam(new Course("CourseCode_99", 60), p.getTimeSlots().get(0)));
        assertThrows(StorageException.class, () -> repository.saveSchedule(bad));

        assertEquals(1, repository.loadExamSchedule().getExams().size());
    }

    @Test
    void removingAStudentRemovesThemFromTheSchedule() {
        saveExampleSchedule(ScheduleStatus.VALID);
        repository.saveData(FileType.STUDENTS, list(new Student("Std_ID_001")));

        ExamSchedule loaded = repository.loadExamSchedule();
        ScheduledExam exam = loaded.getExams().get(0);
        assertEquals(0, exam.getAllocations().get(1).getStudentCount());
        assertEquals(1, exam.getAllocations().get(0).getStudentCount());
    }

    // ------------------------------------------------------------------ errors

    @Test
    void failedSaveChangesNothing() {
        ExamPeriod p = period();
        repository.saveExamPeriod(p);
        repository.saveData(FileType.COURSES, list(new Course("CourseCode_01", 90)));

        Course fine = new Course("CourseCode_02", 60);
        Course bad = new Course("CourseCode_03", 60);
        bad.setFixedTimeSlot(new TimeSlot(LocalDate.of(2030, 1, 1), 1, LocalTime.of(9, 0), LocalTime.of(11, 0)));
        assertThrows(StorageException.class, () -> repository.saveData(FileType.COURSES, list(fine, bad)));

        assertEquals(List.of("CourseCode_01"), codesOf(repository.loadCurrentData(FileType.COURSES)));
    }

    @Test
    void wrongObjectsInTheListAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> repository.saveData(FileType.STUDENTS, list(new Course("CourseCode_01", 90))));
    }
}
