package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A course and its exam: duration, difficulty and needed classroom features. */
public class Course {
    private final String code;
    private int examDuration;
    private int difficultyLevel = 1;
    private final List<String> requiredFeatures = new ArrayList<>();
    private final List<Student> students = new ArrayList<>();
    private TimeSlot fixedTimeSlot;

    public Course(String code, int examDuration) {
        this.code = code;
        setExamDuration(examDuration);
    }

    /** Adds the student to this course and the course to the student. */
    public void addStudent(Student student) {
        if (!students.contains(student)) {
            students.add(student);
            student.addCourse(this);
        }
    }

    public int getStudentCount() {
        return students.size();
    }

    public void addRequiredFeature(String feature) {
        requiredFeatures.add(feature);
    }

    public String getCode() { return code; }
    public int getExamDuration() { return examDuration; }
    public void setExamDuration(int examDuration) {
        if (examDuration <= 0) {
            throw new IllegalArgumentException("Exam duration must be positive: " + examDuration);
        }
        this.examDuration = examDuration;
    }
    public int getDifficultyLevel() { return difficultyLevel; }
    public void setDifficultyLevel(int difficultyLevel) {
        if (difficultyLevel < 1 || difficultyLevel > 3) {
            throw new IllegalArgumentException("Difficulty level must be 1, 2 or 3: " + difficultyLevel);
        }
        this.difficultyLevel = difficultyLevel;
    }
    public List<String> getRequiredFeatures() { return Collections.unmodifiableList(requiredFeatures); }
    public List<Student> getStudents() { return Collections.unmodifiableList(students); }
    public TimeSlot getFixedTimeSlot() { return fixedTimeSlot; }
    public void setFixedTimeSlot(TimeSlot fixedTimeSlot) { this.fixedTimeSlot = fixedTimeSlot; }
}
