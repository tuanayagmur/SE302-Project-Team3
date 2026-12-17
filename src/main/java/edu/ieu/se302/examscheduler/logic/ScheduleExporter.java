package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;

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
import javafx.print.PrinterJob;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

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
     * Prints the schedule with the JavaFX printing API, so the print dialog belongs to the program
     * (the AWT print dialog froze the JavaFX window on macOS). Returns false if the user cancels.
     */
    public boolean print(ExamSchedule schedule) {
        List<String> lines = buildLines(schedule);
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            throw new IllegalStateException("No printer is installed");
        }
        job.getJobSettings().setJobName("Exam Schedule");
        if (!job.showPrintDialog(null)) {
            job.cancelJob();
            return false;
        }

        PageLayout layout = job.getJobSettings().getPageLayout();
        int perPage = Math.max(1, (int) (layout.getPrintableHeight() / 12));
        for (int start = 0; start < lines.size(); start += perPage) {
            int end = Math.min(start + perPage, lines.size());
            Text page = new Text(String.join("\n", lines.subList(start, end)));
            page.setFont(Font.font("Monospaced", 9));
            if (!job.printPage(page)) {
                job.cancelJob();
                throw new IllegalStateException("Printing failed");
            }
        }
        return job.endJob();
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
