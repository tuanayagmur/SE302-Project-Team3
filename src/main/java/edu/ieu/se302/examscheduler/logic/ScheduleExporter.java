package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

public class ScheduleExporter {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    List<String> buildLines(ExamSchedule schedule) {
        if (schedule == null) {
            throw new IllegalArgumentException("Schedule cannot be null");
        }

        List<ScheduledExam> sortedExams = new ArrayList<>(schedule.getExams());
        sortedExams.sort(Comparator
                .comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparingInt(e -> e.getTimeSlot().getSlotNumber())
                .thenComparing(e -> e.getCourse().getCode()));

        // the course and classroom columns are as wide as the longest name, so long codes do not touch
        int courseWidth = "Course".length();
        int roomWidth = "Classroom".length();
        for (ScheduledExam exam : sortedExams) {
            courseWidth = Math.max(courseWidth, exam.getCourse().getCode().length());
            for (ClassroomAllocation a : exam.getAllocations()) {
                roomWidth = Math.max(roomWidth, a.getClassroom().getName().length());
            }
        }
        String format = "%-12s%-13s%-" + (courseWidth + 2) + "s%-" + (roomWidth + 2) + "s%-10s%s";

        List<String> lines = new ArrayList<>();
        lines.add("EXAM SCHEDULE");
        lines.add("");
        lines.add(String.format(format,
                "Date", "Time", "Course", "Classroom", "Students", "Invigilators"));
        for (ScheduledExam exam : sortedExams) {
            for (ClassroomAllocation a : exam.getAllocations()) {
                String invigilators = a.getInvigilators().stream()
                        .map(Invigilator::getName)
                        .collect(Collectors.joining(", "));
                lines.add(String.format(format,
                        exam.getTimeSlot().getDate().format(DATE_FORMATTER),
                        exam.getStartTime().format(TIME_FORMATTER) + "-" + exam.getEndTime().format(TIME_FORMATTER),
                        exam.getCourse().getCode(),
                        a.getClassroom().getName(),
                        a.getStudentCount() + "/" + a.getClassroom().getCapacity(),
                        invigilators));
            }
        }
        return lines;
    }

    /**
     * Prints the schedule (FR 21). The pages look the same as the PDF file: the PDF is made in a temporary file,
     * each page is drawn as a picture and printed with the JavaFX printing API, so the print dialog belongs to
     * the program (the AWT print dialog froze the JavaFX window on macOS). Returns false if the user cancels.
     */
    public boolean print(ExamSchedule schedule) {
        if (schedule == null) {
            throw new IllegalArgumentException("Schedule cannot be null");
        }
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            throw new IllegalStateException("No printer is installed");
        }
        job.getJobSettings().setJobName("Exam Schedule");
        job.getJobSettings().setPageLayout(job.getPrinter().createPageLayout(
                Paper.A4, PageOrientation.LANDSCAPE, Printer.MarginType.DEFAULT));
        if (!job.showPrintDialog(null)) {
            job.cancelJob();
            return false;
        }

        PageLayout layout = job.getJobSettings().getPageLayout();
        File temp = null;
        try {
            temp = File.createTempFile("exam-schedule", ".pdf");
            new PdfExporter().exportToPdf(schedule, temp);
            try (PDDocument pdf = Loader.loadPDF(temp)) {
                PDFRenderer renderer = new PDFRenderer(pdf);
                for (int i = 0; i < pdf.getNumberOfPages(); i++) {
                    ImageView page = new ImageView(toFxImage(renderer.renderImageWithDPI(i, 200, ImageType.RGB)));
                    page.setPreserveRatio(true);
                    page.setSmooth(true);
                    page.setFitWidth(layout.getPrintableWidth());
                    page.setFitHeight(layout.getPrintableHeight());
                    if (!job.printPage(layout, page)) {
                        job.cancelJob();
                        throw new IllegalStateException("Printing failed");
                    }
                }
            }
        } catch (IOException e) {
            job.cancelJob();
            throw new UncheckedIOException(e);
        } finally {
            if (temp != null) {
                temp.delete();
            }
        }
        return job.endJob();
    }

    /** Copies a drawn page into a JavaFX image (the program does not use the javafx-swing module). */
    private static WritableImage toFxImage(BufferedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
        WritableImage result = new WritableImage(w, h);
        result.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0, w);
        return result;
    }

    /**
     * Exports the schedule as CSV files (FR 20, 54): the given file lists each exam with its classrooms,
     * NAME-students.csv lists the exams of each student, and NAME-invigilators.csv lists the duties of each
     * invigilator (only if invigilators are assigned). Returns the files that were written.
     */
    public List<File> exportToCsv(ExamSchedule schedule, File file) {
        List<ScheduledExam> sortedExams = new ArrayList<>(schedule.getExams());
        sortedExams.sort(Comparator
                .comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparingInt(e -> e.getTimeSlot().getSlotNumber())
                .thenComparing(e -> e.getCourse().getCode()));
        List<File> files = new ArrayList<>();

        // one line for each classroom of each exam
        try (PrintWriter out = new PrintWriter(file, StandardCharsets.UTF_8)) {
            out.println("Date,Slot,Start,End,Course,Classroom,Students,Invigilators");
            for (ScheduledExam exam : sortedExams) {
                for (ClassroomAllocation a : exam.getAllocations()) {
                    String invigilators = a.getInvigilators().stream()
                            .map(Invigilator::getName)
                            .collect(Collectors.joining("; "));
                    out.println(timeColumns(exam) + ","
                            + exam.getCourse().getCode() + ","
                            + a.getClassroom().getName() + ","
                            + a.getStudentCount() + ","
                            + invigilators);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        files.add(file);

        // one line for each exam of each student, sorted by student ID and time
        List<String[]> studentRows = new ArrayList<>();
        for (ScheduledExam exam : sortedExams) {
            for (ClassroomAllocation a : exam.getAllocations()) {
                for (var student : a.getStudents()) {
                    studentRows.add(new String[] {student.getId(), timeColumns(exam) + ","
                            + exam.getCourse().getCode() + "," + a.getClassroom().getName()});
                }
            }
        }
        studentRows.sort(Comparator.comparing((String[] r) -> r[0]));
        File studentsFile = sibling(file, "-students.csv");
        try (PrintWriter out = new PrintWriter(studentsFile, StandardCharsets.UTF_8)) {
            out.println("Student,Date,Slot,Start,End,Course,Classroom");
            for (String[] row : studentRows) {
                out.println(row[0] + "," + row[1]);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        files.add(studentsFile);

        // one line for each duty of each invigilator
        List<String[]> dutyRows = new ArrayList<>();
        for (ScheduledExam exam : sortedExams) {
            for (ClassroomAllocation a : exam.getAllocations()) {
                for (Invigilator invigilator : a.getInvigilators()) {
                    dutyRows.add(new String[] {invigilator.getName(), timeColumns(exam) + ","
                            + exam.getCourse().getCode() + "," + a.getClassroom().getName()});
                }
            }
        }
        if (!dutyRows.isEmpty()) {
            dutyRows.sort(Comparator.comparing((String[] r) -> r[0]));
            File dutiesFile = sibling(file, "-invigilators.csv");
            try (PrintWriter out = new PrintWriter(dutiesFile, StandardCharsets.UTF_8)) {
                out.println("Invigilator,Date,Slot,Start,End,Course,Classroom");
                for (String[] row : dutyRows) {
                    out.println(row[0] + "," + row[1]);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            files.add(dutiesFile);
        }
        return files;
    }

    private static String timeColumns(ScheduledExam exam) {
        return exam.getTimeSlot().getDate().format(DATE_FORMATTER) + ","
                + exam.getTimeSlot().getSlotNumber() + ","
                + exam.getStartTime().format(TIME_FORMATTER) + ","
                + exam.getEndTime().format(TIME_FORMATTER);
    }

    // exam-schedule.csv -> exam-schedule-students.csv
    private static File sibling(File file, String ending) {
        String name = file.getName();
        String base = name.toLowerCase().endsWith(".csv") ? name.substring(0, name.length() - 4) : name;
        return new File(file.getAbsoluteFile().getParentFile(), base + ending);
    }
}
