package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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
        List<ScheduledExam> exams = s.getExams();

        for (ScheduledExam exam : exams) {
            checkExam(exam, errors);
        }
        // each pair is checked once, so a problem is not reported twice
        for (int i = 0; i < exams.size(); i++) {
            for (int j = i + 1; j < exams.size(); j++) {
                checkPair(exams.get(i), exams.get(j), errors);
            }
        }
        checkDailyLimit(exams, null, errors);
        return errors;
    }

    /**
     * Checks moving exam e to slot t against the other exams of the schedule.
     * Only problems caused by the move are returned; the move is rejected if the list is not empty (FR 40).
     */
    public List<String> checkMove(ScheduledExam e, TimeSlot t) {
        if (schedule == null) {
            throw new IllegalStateException("validate(s) must be called before checkMove");
        }
        List<String> errors = new ArrayList<>();
        TimeSlot old = e.getTimeSlot();
        e.setTimeSlot(t);
        try {
            checkExam(e, errors);
            for (ScheduledExam other : schedule.getExams()) {
                if (other != e) {
                    checkPair(e, other, errors);
                }
            }
            checkDailyLimit(schedule.getExams(), e, errors);
        } finally {
            e.setTimeSlot(old); // the exam is only moved if the controller accepts the move
        }
        return errors;
    }

    // Rules 1, 5 and 7: checks that need only one exam
    private void checkExam(ScheduledExam exam, List<String> errors) {
        String code = exam.getCourse().getCode();
        TimeSlot slot = exam.getTimeSlot();

        // Rule 1: the exam has a slot that is long enough (FR 28, 29)
        if (slot == null) {
            errors.add(code + " has no time slot.");
            return;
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

    // Rules 2, 4 and 6: checks between two exams
    private void checkPair(ScheduledExam a, ScheduledExam b, List<String> errors) {
        TimeSlot x = a.getTimeSlot();
        TimeSlot y = b.getTimeSlot();
        if (x == null || y == null || !x.getDate().equals(y.getDate())) {
            return;
        }
        String codes = a.getCourse().getCode() + " and " + b.getCourse().getCode();

        // Rules 2 and 4: students in both exams (FR 30, 32)
        List<Student> shared = new ArrayList<>(a.getStudents());
        shared.retainAll(b.getStudents());
        if (!shared.isEmpty()) {
            if (x.equals(y)) {
                errors.add(codes + " are at the same time for " + ids(shared) + ".");
            } else if (Math.abs(x.getSlotNumber() - y.getSlotNumber()) == 1) {
                errors.add(codes + " are back-to-back for " + ids(shared) + ".");
            }
        }

        // Rule 6: one exam in a classroom at a time, with the changeover time between them (FR 35, 36)
        int changeover = period.getChangeoverTime();
        boolean tooClose = a.getStartTime().isBefore(b.getEndTime().plusMinutes(changeover))
                && b.getStartTime().isBefore(a.getEndTime().plusMinutes(changeover));
        if (!tooClose) {
            return;
        }
        for (ClassroomAllocation p : a.getAllocations()) {
            for (ClassroomAllocation q : b.getAllocations()) {
                if (p.getClassroom() == q.getClassroom()) {
                    errors.add(p.getClassroom().getName() + " has " + codes
                            + (x.equals(y) ? " at the same time." : " with less than " + changeover + " minutes between them."));
                }
            }
        }
    }

    // Rule 3: at most two exams per student per day (FR 31); if moved is given, only its students are checked
    private void checkDailyLimit(List<ScheduledExam> exams, ScheduledExam moved, List<String> errors) {
        Map<Student, Map<LocalDate, Integer>> counts = new HashMap<>();
        for (ScheduledExam exam : exams) {
            if (exam.getTimeSlot() == null) {
                continue;
            }
            for (Student student : exam.getStudents()) {
                if (moved != null && !moved.getStudents().contains(student)) {
                    continue;
                }
                counts.computeIfAbsent(student, k -> new TreeMap<>())
                        .merge(exam.getTimeSlot().getDate(), 1, Integer::sum);
            }
        }
        for (Map.Entry<Student, Map<LocalDate, Integer>> entry : counts.entrySet()) {
            for (Map.Entry<LocalDate, Integer> day : entry.getValue().entrySet()) {
                if (moved != null && !day.getKey().equals(moved.getTimeSlot().getDate())) {
                    continue;
                }
                if (day.getValue() > 2) {
                    errors.add(entry.getKey().getId() + " has " + day.getValue() + " exams on " + day.getKey() + ".");
                }
            }
        }
    }

    // Student IDs for a message; long lists are shortened
    private static String ids(List<Student> students) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(5, students.size()); i++) {
            names.add(students.get(i).getId());
        }
        String text = String.join(", ", names);
        return students.size() > 5 ? text + " and " + (students.size() - 5) + " more" : text;
    }
}
