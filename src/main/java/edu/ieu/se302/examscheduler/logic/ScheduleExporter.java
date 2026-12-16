package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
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

        List<String> lines = new ArrayList<>();
        lines.add("EXAM SCHEDULE");
        lines.add("");
        lines.add(String.format("%-12s%-13s%-12s%-14s%-10s%s",
                "Date", "Time", "Course", "Classroom", "Students", "Invigilators"));
        for (ScheduledExam exam : sortedExams) {
            for (ClassroomAllocation a : exam.getAllocations()) {
                String invigilators = a.getInvigilators().stream()
                        .map(Invigilator::getName)
                        .collect(Collectors.joining(", "));
                lines.add(String.format("%-12s%-13s%-12s%-14s%-10s%s",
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

    public boolean print(ExamSchedule schedule) {
        List<String> lines = buildLines(schedule);
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName("Exam Schedule");
        job.setPrintable((graphics, pageFormat, pageIndex) -> {
            int perPage = (int) (pageFormat.getImageableHeight() / 12);
            int start = pageIndex * perPage;
            if (start >= lines.size()) {
                return Printable.NO_SUCH_PAGE;
            }
            graphics.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 9));
            ((Graphics2D) graphics).translate(pageFormat.getImageableX(), pageFormat.getImageableY());
            int end = Math.min(start + perPage, lines.size());
            for (int i = start; i < end; i++) {
                graphics.drawString(lines.get(i), 0, (i - start + 1) * 12);
            }
            return Printable.PAGE_EXISTS;
        });

        try {
            if (job.printDialog()) {
                job.print();
                return true;
            }
            return false;
        } catch (PrinterException e) {
            throw new IllegalStateException("Printing failed: " + e.getMessage(), e);
        }
    }

    public void exportToCsv(ExamSchedule schedule, File file) {
        List<ScheduledExam> sortedExams = new ArrayList<>(schedule.getExams());
        sortedExams.sort(Comparator
                .comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparingInt(e -> e.getTimeSlot().getSlotNumber())
                .thenComparing(e -> e.getCourse().getCode()));

        try (PrintWriter out = new PrintWriter(file, StandardCharsets.UTF_8)) {
            out.println("Date,Slot,Start,End,Course,Classroom,Students,Invigilators");
            for (ScheduledExam exam : sortedExams) {
                for (ClassroomAllocation a : exam.getAllocations()) {
                    String invigilators = a.getInvigilators().stream()
                            .map(Invigilator::getName)
                            .collect(Collectors.joining("; "));
                    out.println(exam.getTimeSlot().getDate().format(DATE_FORMATTER) + ","
                            + exam.getTimeSlot().getSlotNumber() + ","
                            + exam.getStartTime().format(TIME_FORMATTER) + ","
                            + exam.getEndTime().format(TIME_FORMATTER) + ","
                            + exam.getCourse().getCode() + ","
                            + a.getClassroom().getName() + ","
                            + a.getStudentCount() + ","
                            + invigilators);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
