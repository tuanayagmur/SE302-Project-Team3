package edu.ieu.se302.examscheduler.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The created exam schedule (FR 7, 26). */
public class ExamSchedule {
    private ScheduleStatus status = ScheduleStatus.VALID;
    private final LocalDateTime createdAt = LocalDateTime.now();
    private final List<ScheduledExam> exams = new ArrayList<>();

    public void addExam(ScheduledExam exam) { exams.add(exam); }

    public List<ScheduledExam> getExamsOf(Student student) {
        List<ScheduledExam> result = new ArrayList<>();
        for (ScheduledExam exam : exams) {
            if (student.getCourses().contains(exam.getCourse())) {
                result.add(exam);
            }
        }
        return result;
    }

    /** Called when the data or the exam period changes after the schedule was created (FR 26). */
    public void markOutdated() { status = ScheduleStatus.OUTDATED; }

    /** Called after the schedule is updated or created again without errors. */
    public void markValid() { status = ScheduleStatus.VALID; }

    public ScheduleStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<ScheduledExam> getExams() { return Collections.unmodifiableList(exams); }
}
