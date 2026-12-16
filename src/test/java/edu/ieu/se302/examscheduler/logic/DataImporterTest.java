package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataImporterTest {

    @TempDir
    Path folder;

    private DataRepository repository;
    private DataImporter importer;

    @BeforeEach
    void setUp() {
        repository = new DataRepository(folder.resolve("test.db"));
        importer = new DataImporter(repository);
    }

    @AfterEach
    void tearDown() {
        repository.close();
    }

    private File file(String name, String... lines) throws IOException {
        Path path = folder.resolve(name);
        Files.write(path, String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
        return path.toFile();
    }

    /** Imports a file that must have no problems and saves it. */
    private void importAndSave(FileType type, File file) {
        List<ImportError> errors = importer.importFile(file, type);
        assertEquals(List.of(), errors);
        importer.confirmSave();
    }

    private void importStandardCourses() throws IOException {
        importAndSave(FileType.COURSES, file("courses.txt", "Courses", "CourseCode_01", "CourseCode_02", "CourseCode_03"));
    }

    private void importStandardStudents() throws IOException {
        importAndSave(FileType.STUDENTS, file("students.txt", "Students", "Std_ID_001", "Std_ID_002", "Std_ID_003"));
    }

    // ------------------------------------------------------------------ the three steps

    @Test
    void nothingIsSavedBeforeConfirmSave() throws IOException {
        List<ImportError> errors = importer.importFile(file("courses.txt", "Courses", "CourseCode_01", "CourseCode_02"), FileType.COURSES);

        assertEquals(List.of(), errors);
        assertEquals(new ChangeSummary(2, 0, 0), importer.getChangeSummary());
        assertTrue(repository.loadCurrentData(FileType.COURSES).isEmpty());

        importer.confirmSave();
        assertEquals(2, repository.loadCurrentData(FileType.COURSES).size());
        assertNull(importer.getChangeSummary());
    }

    @Test
    void confirmSaveWithoutImportIsRejected() {
        assertThrows(IllegalStateException.class, () -> importer.confirmSave());
    }

    @Test
    void confirmSaveAfterErrorsIsRejectedAndNothingIsSaved() throws IOException {
        List<ImportError> errors = importer.importFile(file("courses.txt", "Courses", "CourseCode_01;x"), FileType.COURSES);

        assertEquals(1, errors.size());
        assertNull(importer.getChangeSummary());
        assertThrows(IllegalStateException.class, () -> importer.confirmSave());
        assertTrue(repository.loadCurrentData(FileType.COURSES).isEmpty());
    }

    @Test
    void confirmSaveCannotBeCalledTwice() throws IOException {
        importer.importFile(file("students.txt", "Students", "Std_ID_001"), FileType.STUDENTS);
        importer.confirmSave();
        assertThrows(IllegalStateException.class, () -> importer.confirmSave());
    }

    @Test
    void aNewImportThrowsAwayTheLastCheckedFile() throws IOException {
        importer.importFile(file("a.txt", "Students", "Std_ID_001"), FileType.STUDENTS);
        importer.importFile(file("b.txt", "Students", "Std_ID_002;"), FileType.STUDENTS);
        assertThrows(IllegalStateException.class, () -> importer.confirmSave());
        assertTrue(repository.loadCurrentData(FileType.STUDENTS).isEmpty());
    }

    // ------------------------------------------------------------------ FR 23: formatting problems are ignored

    @Test
    void titleEmptyLinesAndExtraSpacesAreIgnored() throws IOException {
        File f = file("students.txt", "﻿Student List", "", "  Std_ID_001  ", "", "", " Std_ID_002\t", "Std_ID_003 ", "");
        assertEquals(List.of(), importer.importFile(f, FileType.STUDENTS));
        importer.confirmSave();

        List<Object> students = repository.loadCurrentData(FileType.STUDENTS);
        assertEquals(3, students.size());
        assertEquals("Std_ID_001", ((Student) students.get(0)).getId());
        assertEquals("Std_ID_002", ((Student) students.get(1)).getId());
    }

    @Test
    void windowsLineEndingsAreAccepted() throws IOException {
        File f = file("students.txt", "Students\r", "Std_ID_001\r", "Std_ID_002\r");
        assertEquals(List.of(), importer.importFile(f, FileType.STUDENTS));
        assertEquals(new ChangeSummary(2, 0, 0), importer.getChangeSummary());
    }

    // ------------------------------------------------------------------ FR 24: errors with file, row and reason

    @Test
    void missingFileIsReported() {
        List<ImportError> errors = importer.importFile(folder.resolve("nothing.txt").toFile(), FileType.STUDENTS);
        assertEquals(1, errors.size());
        assertEquals("nothing.txt", errors.get(0).file());
        assertEquals(0, errors.get(0).row());
    }

    @Test
    void nullFileIsReported() {
        assertEquals(1, importer.importFile(null, FileType.STUDENTS).size());
    }

    @Test
    void fileWithoutRecordsIsAnErrorSoNoDataIsWipedByMistake() throws IOException {
        importAndSave(FileType.STUDENTS, file("students.txt", "Students", "Std_ID_001"));

        List<ImportError> errors = importer.importFile(file("empty.txt", "Students", "", "  "), FileType.STUDENTS);
        assertEquals(1, errors.size());
        assertEquals("empty.txt", errors.get(0).file());
        assertEquals(0, errors.get(0).row());
        assertEquals(1, repository.loadCurrentData(FileType.STUDENTS).size());
    }

    @Test
    void completelyEmptyFileIsAnError() throws IOException {
        assertEquals(1, importer.importFile(file("empty.txt"), FileType.COURSES).size());
    }

    @Test
    void fileThatIsNotUtf8IsReported() throws IOException {
        Path path = folder.resolve("latin1.txt");
        Files.write(path, new byte[] {'T', '\n', (byte) 0xE9, (byte) 0xFF, '\n'});
        List<ImportError> errors = importer.importFile(path.toFile(), FileType.STUDENTS);
        assertEquals(1, errors.size());
        assertEquals(0, errors.get(0).row());
    }

    @Test
    void errorsHaveFileRowAndReason() throws IOException {
        List<ImportError> errors = importer.importFile(
                file("courses.txt", "Courses", "CourseCode_01", "", "Course;Code", "CourseCode_01", "CourseCode_02"), FileType.COURSES);

        assertEquals(2, errors.size());
        assertEquals("courses.txt", errors.get(0).file());
        assertEquals(4, errors.get(0).row()); // the empty line 3 is counted, the title is line 1
        assertTrue(errors.get(0).reason().contains(";"));
        assertEquals(5, errors.get(1).row());
        assertTrue(errors.get(1).reason().contains("twice"));
        assertTrue(errors.get(1).reason().contains("line 2"));
        assertTrue(errors.get(0).toString().startsWith("courses.txt, line 4: "));
    }

    @Test
    void allProblemsOfAFileAreReportedTogether() throws IOException {
        List<ImportError> errors = importer.importFile(file("classrooms.txt", "Classrooms",
                "Classroom_01;40",
                "Classroom_02;abc",
                "Classroom_03",
                "Classroom_04;0",
                "Classroom_05;-5",
                "Classroom_06;1.5",
                ";30",
                "Classroom_01;50",
                "Classroom_07;10;20"), FileType.CLASSROOMS);

        assertEquals(List.of(3, 4, 5, 6, 7, 8, 9, 10), errors.stream().map(ImportError::row).toList());
        assertTrue(errors.get(0).reason().contains("abc"));
        assertTrue(errors.get(3).reason().contains("-5"));
        assertTrue(errors.get(5).reason().contains("empty"));
        assertTrue(errors.get(6).reason().contains("twice"));
    }

    // ------------------------------------------------------------------ the six file types

    @Test
    void coursesAreImported() throws IOException {
        importStandardCourses();
        List<Object> courses = repository.loadCurrentData(FileType.COURSES);
        assertEquals(3, courses.size());
        assertEquals("CourseCode_01", ((Course) courses.get(0)).getCode());
        assertEquals(120, ((Course) courses.get(0)).getExamDuration()); // the default duration
    }

    @Test
    void newCoursesGetTheDefaultDurationOfTheExamPeriod() throws IOException {
        ExamPeriod p = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 15));
        p.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        p.setDefaultExamDuration(75);
        repository.saveExamPeriod(p);

        importStandardCourses();
        assertEquals(75, ((Course) repository.loadCurrentData(FileType.COURSES).get(0)).getExamDuration());
    }

    @Test
    void importingCoursesAgainKeepsTheirDetailsAndShowsTheChanges() throws IOException {
        importStandardCourses();
        importAndSave(FileType.DURATIONS, file("durations.txt", "Durations", "CourseCode_01;90"));

        List<ImportError> errors = importer.importFile(
                file("courses2.txt", "Courses", "CourseCode_01", "CourseCode_04", "CourseCode_05"), FileType.COURSES);
        assertEquals(List.of(), errors);
        assertEquals(new ChangeSummary(2, 0, 2), importer.getChangeSummary());
        importer.confirmSave();

        List<Object> courses = repository.loadCurrentData(FileType.COURSES);
        assertEquals(3, courses.size());
        assertEquals("CourseCode_01", ((Course) courses.get(0)).getCode());
        assertEquals(90, ((Course) courses.get(0)).getExamDuration());
    }

    @Test
    void studentsAreImportedAndReplaced() throws IOException {
        importStandardStudents();
        assertEquals(3, repository.loadCurrentData(FileType.STUDENTS).size());

        assertEquals(List.of(), importer.importFile(file("s2.txt", "Students", "Std_ID_003", "Std_ID_004"), FileType.STUDENTS));
        assertEquals(new ChangeSummary(1, 0, 2), importer.getChangeSummary());
        importer.confirmSave();
        assertEquals(2, repository.loadCurrentData(FileType.STUDENTS).size());
    }

    @Test
    void studentLineWithTwoValuesIsAnError() throws IOException {
        List<ImportError> errors = importer.importFile(file("s.txt", "Students", "Std_ID_001, Std_ID_002"), FileType.STUDENTS);
        assertEquals(1, errors.size());
        assertEquals(2, errors.get(0).row());
    }

    @Test
    void classroomsAreImported() throws IOException {
        importAndSave(FileType.CLASSROOMS, file("classrooms.txt", "Classrooms", "Classroom_01; 40", "Classroom_02 ;100"));

        List<Object> rooms = repository.loadCurrentData(FileType.CLASSROOMS);
        assertEquals(2, rooms.size());
        assertEquals(40, ((Classroom) rooms.get(0)).getCapacity());
        assertEquals("Classroom_02", ((Classroom) rooms.get(1)).getName());
    }

    @Test
    void classroomChangesAreCounted() throws IOException {
        importAndSave(FileType.CLASSROOMS, file("c1.txt", "Classrooms", "Classroom_01;40", "Classroom_02;50", "Classroom_03;60"));

        assertEquals(List.of(), importer.importFile(
                file("c2.txt", "Classrooms", "Classroom_01;40", "Classroom_02;55", "Classroom_04;20"), FileType.CLASSROOMS));
        assertEquals(new ChangeSummary(1, 1, 1), importer.getChangeSummary());
        importer.confirmSave();

        List<Object> rooms = repository.loadCurrentData(FileType.CLASSROOMS);
        assertEquals(3, rooms.size());
        assertEquals(55, ((Classroom) rooms.get(1)).getCapacity());
    }

    @Test
    void classroomsKeepTheirFeaturesWhenTheCapacityChanges() throws IOException {
        Classroom room = new Classroom("Classroom_01", 40);
        room.addFeature("Computers");
        repository.saveData(FileType.CLASSROOMS, List.of(room));

        importAndSave(FileType.CLASSROOMS, file("c.txt", "Classrooms", "Classroom_01;45"));
        Classroom loaded = (Classroom) repository.loadCurrentData(FileType.CLASSROOMS).get(0);
        assertEquals(45, loaded.getCapacity());
        assertEquals(List.of("Computers"), loaded.getFeatures());
    }

    @Test
    void invigilatorsAreImportedAndKeepTheirUnavailableTimes() throws IOException {
        ExamPeriod p = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 15));
        p.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        repository.saveExamPeriod(p);
        Invigilator invigilator = new Invigilator("Ayse Yilmaz");
        invigilator.addUnavailableTimeSlot(p.getTimeSlots().get(0));
        repository.saveData(FileType.INVIGILATORS, List.of(invigilator));

        List<ImportError> errors = importer.importFile(
                file("inv.txt", "Invigilators", "Ayse Yilmaz", "Mehmet Kaya"), FileType.INVIGILATORS);
        assertEquals(List.of(), errors);
        assertEquals(new ChangeSummary(1, 0, 0), importer.getChangeSummary());
        importer.confirmSave();

        List<Object> loaded = repository.loadCurrentData(FileType.INVIGILATORS);
        assertEquals(2, loaded.size());
        assertEquals(1, ((Invigilator) loaded.get(0)).getUnavailableTimeSlots().size());
    }

    // ------------------------------------------------------------------ durations

    @Test
    void durationsChangeTheCourses() throws IOException {
        importStandardCourses();
        assertEquals(List.of(), importer.importFile(
                file("d.txt", "Durations", "CourseCode_01;90", "CourseCode_02; 60", "CourseCode_03;120"), FileType.DURATIONS));
        assertEquals(new ChangeSummary(0, 2, 0), importer.getChangeSummary()); // 120 is the default, so it is no change
        importer.confirmSave();

        List<Object> courses = repository.loadCurrentData(FileType.COURSES);
        assertEquals(90, ((Course) courses.get(0)).getExamDuration());
        assertEquals(60, ((Course) courses.get(1)).getExamDuration());
        assertEquals(120, ((Course) courses.get(2)).getExamDuration());
    }

    @Test
    void durationsOfUnknownCoursesAndWrongNumbersAreReported() throws IOException {
        importStandardCourses();
        List<ImportError> errors = importer.importFile(file("d.txt", "Durations",
                "CourseCode_01;90",
                "CourseCode_99;60",
                "CourseCode_02;ninety",
                "CourseCode_03;0",
                "CourseCode_01;45"), FileType.DURATIONS);

        assertEquals(List.of(3, 4, 5, 6), errors.stream().map(ImportError::row).toList());
        assertTrue(errors.get(0).reason().contains("CourseCode_99"));
        assertTrue(errors.get(1).reason().contains("ninety"));
        assertTrue(errors.get(3).reason().contains("twice"));
        assertEquals(120, ((Course) repository.loadCurrentData(FileType.COURSES).get(0)).getExamDuration());
    }

    @Test
    void durationsWithoutCoursesAreReported() throws IOException {
        List<ImportError> errors = importer.importFile(file("d.txt", "Durations", "CourseCode_01;90"), FileType.DURATIONS);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).reason().contains("import the list of courses first"));
    }

    // ------------------------------------------------------------------ attendance

    @Test
    void attendanceIsImported() throws IOException {
        importStandardCourses();
        importStandardStudents();
        File f = file("attendance.txt", "Attendance",
                "CourseCode_01",
                "['Std_ID_001', 'Std_ID_002']",
                "",
                "CourseCode_02",
                "[\"Std_ID_003\"]",
                "CourseCode_03",
                "[]");
        assertEquals(List.of(), importer.importFile(f, FileType.ATTENDANCE));
        assertEquals(new ChangeSummary(2, 0, 0), importer.getChangeSummary());
        importer.confirmSave();

        List<Object> courses = repository.loadCurrentData(FileType.ATTENDANCE);
        assertEquals(2, ((Course) courses.get(0)).getStudentCount());
        assertEquals("Std_ID_003", ((Course) courses.get(1)).getStudents().get(0).getId());
        assertEquals(0, ((Course) courses.get(2)).getStudentCount());
    }

    @Test
    void attendanceFileWithoutTitleIsAccepted() throws IOException {
        // the sample attendance file of the course starts directly with a course code
        importStandardCourses();
        importStandardStudents();
        File f = file("attendance.txt",
                "CourseCode_01",
                "['Std_ID_001', 'Std_ID_002']",
                "",
                "CourseCode_02",
                "['Std_ID_003']");
        assertEquals(List.of(), importer.importFile(f, FileType.ATTENDANCE));
        importer.confirmSave();
        assertEquals(2, ((Course) repository.loadCurrentData(FileType.ATTENDANCE).get(0)).getStudentCount());
    }

    @Test
    void attendanceListWithoutQuotesAndWithSpacesIsAccepted() throws IOException {
        importStandardCourses();
        importStandardStudents();
        assertEquals(List.of(), importer.importFile(file("a.txt", "Attendance",
                "  CourseCode_01  ", "  [ Std_ID_001 ,Std_ID_002, ]  "), FileType.ATTENDANCE));
        importer.confirmSave();
        assertEquals(2, ((Course) repository.loadCurrentData(FileType.COURSES).get(0)).getStudentCount());
    }

    @Test
    void attendanceChangesAreCounted() throws IOException {
        importStandardCourses();
        importStandardStudents();
        importAndSave(FileType.ATTENDANCE, file("a1.txt", "Attendance",
                "CourseCode_01", "['Std_ID_001']",
                "CourseCode_02", "['Std_ID_002']"));

        assertEquals(List.of(), importer.importFile(file("a2.txt", "Attendance",
                "CourseCode_01", "['Std_ID_001', 'Std_ID_003']",
                "CourseCode_03", "['Std_ID_001']"), FileType.ATTENDANCE));
        // CourseCode_03 is added, CourseCode_01 is changed, CourseCode_02 loses its list
        assertEquals(new ChangeSummary(1, 1, 1), importer.getChangeSummary());
        importer.confirmSave();

        List<Object> courses = repository.loadCurrentData(FileType.COURSES);
        assertEquals(2, ((Course) courses.get(0)).getStudentCount());
        assertEquals(0, ((Course) courses.get(1)).getStudentCount());
        assertEquals(1, ((Course) courses.get(2)).getStudentCount());
    }

    @Test
    void attendanceWithUnknownCoursesAndStudentsIsReported() throws IOException {
        importStandardCourses();
        importStandardStudents();
        List<ImportError> errors = importer.importFile(file("attendance.txt", "Attendance",
                "CourseCode_01",                       // 2
                "['Std_ID_001', 'Std_ID_777', 'Std_ID_888']", // 3
                "CourseCode_99",                       // 4
                "['Std_ID_001']",                      // 5
                "CourseCode_02",                       // 6
                "['Std_ID_001', 'Std_ID_001']"), FileType.ATTENDANCE); // 7

        assertEquals(List.of(3, 4, 7), errors.stream().map(ImportError::row).toList());
        assertTrue(errors.get(0).reason().contains("Std_ID_777, Std_ID_888"));
        assertTrue(errors.get(1).reason().contains("CourseCode_99"));
        assertTrue(errors.get(2).reason().contains("more than once"));
        assertNull(importer.getChangeSummary());
    }

    @Test
    void attendanceWithBrokenListsIsReported() throws IOException {
        importStandardCourses();
        importStandardStudents();
        List<ImportError> errors = importer.importFile(file("attendance.txt", "Attendance",
                "CourseCode_01",                      // 2
                "['Std_ID_001', 'Std_ID_002'",        // 3: no closing bracket
                "CourseCode_02",                      // 4: no list
                "CourseCode_03",                      // 5
                "['Std_ID_001', , 'Std_ID_002']",     // 6: empty ID
                "['Std_ID_003']",                     // 7: list without course
                "CourseCode_01",                      // 8: second block
                "['Std_ID_001']"), FileType.ATTENDANCE);

        assertEquals(List.of(3, 4, 6, 7, 8), errors.stream().map(ImportError::row).toList());
        assertTrue(errors.get(0).reason().contains("']'"));
        assertTrue(errors.get(1).reason().contains("no list of students"));
        assertTrue(errors.get(3).reason().contains("directly after a course code"));
        assertTrue(errors.get(4).reason().contains("two blocks"));
    }

    @Test
    void attendanceWithoutStudentsOrCoursesSavedIsReported() throws IOException {
        List<ImportError> errors = importer.importFile(file("attendance.txt", "Attendance",
                "CourseCode_01", "['Std_ID_001']"), FileType.ATTENDANCE);
        assertEquals(2, errors.size());
        assertEquals(2, errors.get(0).row());
        assertEquals(3, errors.get(1).row());
    }

    @Test
    void manyUnknownStudentsAreShortenedInTheMessage() throws IOException {
        importStandardCourses();
        StringBuilder list = new StringBuilder("[");
        for (int i = 1; i <= 25; i++) {
            list.append(i > 1 ? ", " : "").append("'X_").append(i).append("'");
        }
        List<ImportError> errors = importer.importFile(
                file("attendance.txt", "Attendance", "CourseCode_01", list.append("]").toString()), FileType.ATTENDANCE);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).reason().contains("and 15 more"));
    }
}
