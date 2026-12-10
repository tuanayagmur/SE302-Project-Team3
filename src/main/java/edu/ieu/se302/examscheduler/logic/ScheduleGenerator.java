package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Creates the exam schedule (FR 7, 8, 28-39, 50-52).
 * Step 1 checks if a schedule is possible, step 2 orders the courses.
 * Placing the exams (generate) is added later.
 */
public class ScheduleGenerator {

    private final List<Course> courses;
    private final List<Classroom> classrooms;
    private final ExamPeriod period;

    public ScheduleGenerator(List<Course> courses, List<Classroom> classrooms, ExamPeriod period) {
        this.courses = courses;
        this.classrooms = classrooms;
        this.period = period;
    }

    /** Step 1: returns the problems that make a schedule impossible; empty if there are none. */
    public List<String> checkFeasibility() {
        List<String> errors = new ArrayList<>();

        // FR 50: enough classroom capacity for every course
        int totalCapacity = 0;
        for (Classroom room : classrooms) {
            totalCapacity += room.getCapacity();
        }
        for (Course course : courses) {
            if (course.getStudentCount() > totalCapacity) {
                errors.add(course.getCode() + " has " + course.getStudentCount()
                        + " students but the classrooms have only " + totalCapacity + " seats.");
            }
        }

        // FR 51: every exam fits in at least one time slot
        List<TimeSlot> slots = period.getTimeSlots();
        int longestSlot = 0;
        for (TimeSlot slot : slots) {
            longestSlot = Math.max(longestSlot, slot.getLength());
        }
        for (Course course : courses) {
            if (course.getExamDuration() > longestSlot) {
                errors.add(course.getCode() + " lasts " + course.getExamDuration()
                        + " minutes, which is longer than every time slot.");
            }
        }

        // FR 52: a student has at most 2 exams per day
        Set<LocalDate> days = new HashSet<>();
        for (TimeSlot slot : slots) {
            days.add(slot.getDate());
        }
        Student busiest = null;
        for (Course course : courses) {
            for (Student student : course.getStudents()) {
                if (busiest == null || student.getCourses().size() > busiest.getCourses().size()) {
                    busiest = student;
                }
            }
        }
        if (busiest != null) {
            int daysNeeded = (busiest.getCourses().size() + 1) / 2;
            if (daysNeeded > days.size()) {
                errors.add("The exam period is too short: " + busiest.getId() + " has "
                        + busiest.getCourses().size() + " exams and needs at least " + daysNeeded
                        + " exam days, but there are only " + days.size() + ".");
            }
        }

        return errors;
    }

    /** Step 2: fixed exams first, then most conflicts, then most students, then course code. */
    public List<Course> orderCourses() {
        List<Course> ordered = new ArrayList<>(courses);
        ordered.sort((a, b) -> {
            boolean aFixed = a.getFixedTimeSlot() != null;
            boolean bFixed = b.getFixedTimeSlot() != null;
            if (aFixed != bFixed) {
                return aFixed ? -1 : 1;
            }
            int byConflicts = Integer.compare(countConflicts(b), countConflicts(a));
            if (byConflicts != 0) {
                return byConflicts;
            }
            int byStudents = Integer.compare(b.getStudentCount(), a.getStudentCount());
            if (byStudents != 0) {
                return byStudents;
            }
            return a.getCode().compareTo(b.getCode());
        });
        return ordered;
    }

    /** Two courses conflict if they share at least one student. */
    int countConflicts(Course course) {
        Set<Course> conflicting = new HashSet<>();
        for (Student student : course.getStudents()) {
            conflicting.addAll(student.getCourses());
        }
        conflicting.remove(course);
        return conflicting.size();
    }
}
