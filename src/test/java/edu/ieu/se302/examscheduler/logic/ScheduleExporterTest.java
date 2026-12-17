package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScheduleExporterTest {

    private static final String HEADER = "Date,Slot,Start,End,Course,Classroom,Students,Invigilators";

    @TempDir
    Path tempDir;

    private final ScheduleExporter exporter = new ScheduleExporter();

    @Test
    void csvHasHeaderAndOneRowPerClassroom() throws IOException {
        File file = tempDir.resolve("schedule.csv").toFile();

        exporter.exportToCsv(createSchedule(), file);

        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertEquals(HEADER, lines.get(0));
        assertEquals("21.12.2026,1,09:00,10:00,CSE101,A101,2,Ali; Veli", lines.get(1));
    }

    @Test
    void studentAndInvigilatorFilesAreWritten() throws IOException {
        File file = tempDir.resolve("schedule.csv").toFile();

        List<File> files = exporter.exportToCsv(createSchedule(), file);

        assertEquals(3, files.size());
        assertEquals(List.of("Student,Date,Slot,Start,End,Course,Classroom",
                        "S1,21.12.2026,1,09:00,10:00,CSE101,A101",
                        "S2,21.12.2026,1,09:00,10:00,CSE101,A101"),
                Files.readAllLines(tempDir.resolve("schedule-students.csv"), StandardCharsets.UTF_8));
        assertEquals(3, Files.readAllLines(tempDir.resolve("schedule-invigilators.csv"), StandardCharsets.UTF_8).size());
    }

    @Test
    void emptyScheduleGivesOnlyTheHeader() throws IOException {
        File file = tempDir.resolve("empty.csv").toFile();

        exporter.exportToCsv(new ExamSchedule(), file);

        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        assertEquals(List.of(HEADER), lines);
    }

    @Test
    void printTextHasHeaderAndOneLinePerClassroom() {
        assertEquals(4, exporter.buildLines(createSchedule()).size());
    }

    @Test
    void printWithoutScheduleGivesError() {
        assertThrows(IllegalArgumentException.class, () -> exporter.print(null));
    }

    // One exam (60 minutes, 09:00-10:00) in one classroom with 2 students and 2 invigilators.
    private ExamSchedule createSchedule() {
        Course course = new Course("CSE101", 60);
        TimeSlot slot = new TimeSlot(LocalDate.of(2026, 12, 21), 1, LocalTime.of(9, 0), LocalTime.of(11, 0));
        ClassroomAllocation allocation = new ClassroomAllocation(new Classroom("A101", 50));
        allocation.addStudent(new Student("S1"));
        allocation.addStudent(new Student("S2"));
        allocation.setInvigilators(List.of(new Invigilator("Ali"), new Invigilator("Veli")));

        ScheduledExam exam = new ScheduledExam(course, slot);
        exam.addAllocation(allocation);
        ExamSchedule schedule = new ExamSchedule();
        schedule.addExam(exam);
        return schedule;
    }
}
