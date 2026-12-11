package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.TimeSlot;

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

    public void print(ExamSchedule schedule) {
        if (schedule == null) {
            throw new IllegalArgumentException("Schedule cannot be null");
        }

        List<ScheduledExam> sortedExams = new ArrayList<>(schedule.getExams());
        sortedExams.sort(Comparator
                .comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparingInt(e -> e.getTimeSlot().getSlotNumber())
                .thenComparing(e -> e.getCourse().getCode()));

        for (ScheduledExam exam : sortedExams) {
            TimeSlot slot = exam.getTimeSlot();
            System.out.printf("%s | %s (Slot %d, %s-%s, %d min)%n",
                    slot.getDate().format(DATE_FORMATTER),
                    exam.getCourse().getCode(),
                    slot.getSlotNumber(),
                    exam.getStartTime().format(TIME_FORMATTER),
                    exam.getEndTime().format(TIME_FORMATTER),
                    exam.getCourse().getExamDuration());

            for (ClassroomAllocation allocation : exam.getAllocations()) {
                String invigilators = allocation.getInvigilators().stream()
                        .map(Invigilator::getName)
                        .collect(Collectors.joining(", "));
                System.out.printf("   - %s (%d/%d): invigilators=[%s]%n",
                        allocation.getClassroom().getName(),
                        allocation.getStudentCount(),
                        allocation.getClassroom().getCapacity(),
                        invigilators);
            }
        }
    }
}
