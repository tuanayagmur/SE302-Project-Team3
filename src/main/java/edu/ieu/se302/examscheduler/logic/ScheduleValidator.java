package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks the hard rules on a schedule (FR 28-38, NFR 8)
 * and checks an exam that the user moves by hand (FR 19, 40).
 */
public class ScheduleValidator {

    private final ExamPeriod period;
    private ExamSchedule schedule; // the schedule that was validated last and is shown to the user

    public ScheduleValidator(ExamPeriod period) {
        this.period = period;
    }

    /** Returns every broken hard rule; an empty list means the schedule is valid. */
    public List<String> validate(ExamSchedule s) {
        schedule = s;
        List<String> errors = new ArrayList<>();

        for (ScheduledExam exam : s.getExams()) {
            String code = exam.getCourse().getCode();
            TimeSlot slot = exam.getTimeSlot();

            // Rule 1: the exam has a slot that is long enough (FR 28, 29)
            if (slot == null) {
                errors.add(code + " has no time slot.");
                continue;
            }
            if (slot.getLength() < exam.getCourse().getExamDuration()) {
                errors.add(code + " is longer than its time slot " + slot + ".");
            }

            // Rule 5: every student has a seat (FR 33)
            int seated = 0;
            for (ClassroomAllocation allocation : exam.getAllocations()) {
                seated += allocation.getStudentCount();
            }
            if (seated < exam.getStudents().size()) {
                errors.add(code + ": only " + seated + " of " + exam.getStudents().size() + " students have a seat.");
            }

            // Rule 7: classrooms are available and have the needed features (FR 37, 38)
            for (ClassroomAllocation allocation : exam.getAllocations()) {
                Classroom room = allocation.getClassroom();
                if (!room.isAvailable(slot)) {
                    errors.add(code + ": " + room.getName() + " is not available at " + slot + ".");
                }
                for (String feature : exam.getCourse().getRequiredFeatures()) {
                    if (!room.hasFeature(feature)) {
                        errors.add(code + ": " + room.getName() + " does not have " + feature + ".");
                    }
                }
            }
        }

        // Rules 2-4: the exams of each student (FR 30-32)
        Map<Student, List<ScheduledExam>> examsOfStudent = new HashMap<>();
        for (ScheduledExam exam : s.getExams()) {
            for (Student student : exam.getStudents()) {
                examsOfStudent.computeIfAbsent(student, k -> new ArrayList<>()).add(exam);
            }
        }
        for (Map.Entry<Student, List<ScheduledExam>> entry : examsOfStudent.entrySet()) {
            String id = entry.getKey().getId();
            List<ScheduledExam> exams = entry.getValue();
            for (ScheduledExam a : exams) {
                int sameDay = 0;
                for (ScheduledExam b : exams) {
                    if (a == b || a.getTimeSlot() == null || b.getTimeSlot() == null) {
                        continue;
                    }
                    if (a.getTimeSlot().equals(b.getTimeSlot())) {
                        errors.add(id + " has " + a.getCourse().getCode() + " and " + b.getCourse().getCode() + " at the same time.");
                    }
                    if (a.getTimeSlot().getDate().equals(b.getTimeSlot().getDate())) {
                        sameDay++;
                        if (Math.abs(a.getTimeSlot().getSlotNumber() - b.getTimeSlot().getSlotNumber()) == 1) {
                            errors.add(id + " has " + a.getCourse().getCode() + " and " + b.getCourse().getCode() + " back-to-back.");
                        }
                    }
                }
                if (sameDay + 1 > 2) {
                    errors.add(id + " has more than two exams on " + a.getTimeSlot().getDate() + ".");
                }
            }
        }

        // Rule 6: one exam in a classroom at a time (FR 35)
        for (ScheduledExam a : s.getExams()) {
            for (ScheduledExam b : s.getExams()) {
                if (a == b || a.getTimeSlot() == null || !a.getTimeSlot().equals(b.getTimeSlot())) {
                    continue;
                }
                for (ClassroomAllocation x : a.getAllocations()) {
                    for (ClassroomAllocation y : b.getAllocations()) {
                        if (x.getClassroom() == y.getClassroom()) {
                            errors.add(x.getClassroom().getName() + " has " + a.getCourse().getCode()
                                    + " and " + b.getCourse().getCode() + " at the same time.");
                        }
                    }
                }
            }
        }

        return errors;
    }

    /** Checks moving exam e to slot t; the move is rejected if the list is not empty (FR 40). */
    public List<String> checkMove(ScheduledExam e, TimeSlot t) {
        TimeSlot old = e.getTimeSlot();
        e.setTimeSlot(t);
        List<String> errors = validate(schedule);
        e.setTimeSlot(old);
        return errors;
    }
}
