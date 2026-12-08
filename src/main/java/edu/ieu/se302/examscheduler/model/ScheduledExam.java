package edu.ieu.se302.examscheduler.model;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** The exam of one course: its time slot and its classrooms (FR 7, 28). */
public class ScheduledExam {
    private final Course course;
    private TimeSlot timeSlot;
    private final List<ClassroomAllocation> allocations = new ArrayList<>();

    public ScheduledExam(Course course, TimeSlot timeSlot) {
        this.course = course;
        this.timeSlot = timeSlot;
    }

    public LocalTime getStartTime() { return timeSlot.getStartTime(); }

    public LocalTime getEndTime() { return timeSlot.getStartTime().plusMinutes(course.getExamDuration()); }

    public List<Student> getStudents() { return course.getStudents(); }

    public void addAllocation(ClassroomAllocation allocation) { allocations.add(allocation); }

    public Course getCourse() { return course; }
    public TimeSlot getTimeSlot() { return timeSlot; }
    public void setTimeSlot(TimeSlot timeSlot) { this.timeSlot = timeSlot; }
    public List<ClassroomAllocation> getAllocations() { return allocations; }
}
