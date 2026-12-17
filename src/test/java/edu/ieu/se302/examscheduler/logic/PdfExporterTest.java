package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

class PdfExporterTest {

    @TempDir
    Path dir;

    private ExamSchedule schedule(int exams) {
        ExamSchedule schedule = new ExamSchedule();
        for (int i = 0; i < exams; i++) {
            Course course = new Course(String.format("CourseCode_%02d", i + 1), 90);
            course.addStudent(new Student("Std_ID_" + i));
            TimeSlot slot = new TimeSlot(LocalDate.of(2027, 1, 11).plusDays(i / 2), 1 + 2 * (i % 2),
                    LocalTime.of(9 + 5 * (i % 2), 0), LocalTime.of(11 + 5 * (i % 2), 0));
            ScheduledExam exam = new ScheduledExam(course, slot);
            ClassroomAllocation room = new ClassroomAllocation(new Classroom("Classroom_01", 40));
            room.addStudent(course.getStudents().get(0));
            room.setInvigilators(List.of(new Invigilator("Ayşe Yılmaz")));
            exam.addAllocation(room);
            schedule.addExam(exam);
        }
        return schedule;
    }

    @Test
    void pdfHasTheExamsTheDaysAndPageNumbers() throws Exception {
        File file = dir.resolve("schedule.pdf").toFile();
        new PdfExporter().exportToPdf(schedule(4), file);

        try (PDDocument pdf = Loader.loadPDF(file)) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Exam Schedule"));
            assertTrue(text.contains("Monday, 11 January 2027"));
            assertTrue(text.contains("CourseCode_04"));
            assertTrue(text.contains("09:00 - 10:30"));
            assertTrue(text.contains("Ayse Yilmaz"), "Turkish letters the font lacks are written without marks");
            assertTrue(text.contains("Page 1 of 1"));
        }
    }

    @Test
    void longScheduleGetsMorePagesWithTheirNumbers() throws Exception {
        File file = dir.resolve("long.pdf").toFile();
        new PdfExporter().exportToPdf(schedule(80), file);

        try (PDDocument pdf = Loader.loadPDF(file)) {
            int pages = pdf.getNumberOfPages();
            assertTrue(pages > 1);
            assertTrue(new PDFTextStripper().getText(pdf).contains("Page " + pages + " of " + pages));
        }
    }

    @Test
    void longCellsAreWrapped() throws Exception {
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        List<String> lines = PdfExporter.wrap("Classroom_01 (40), Classroom_02 (30), Classroom_03 (20)", font, 120);
        assertTrue(lines.size() > 1);
        assertEquals("Classroom_01 (40), Classroom_02 (30), Classroom_03 (20)", String.join(" ", lines));
    }
}
