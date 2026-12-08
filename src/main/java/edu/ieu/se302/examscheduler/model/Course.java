package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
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
        this.examDuration = examDuration;
    }

    public void addStudent(Student student) {
        students.add(student);
    }

    public int getStudentCount() {
        return students.size();
    }

    public void addRequiredFeature(String feature) {
        requiredFeatures.add(feature);
    }

    public String getCode() { return code; }
    public int getExamDuration() { return examDuration; }
    public void setExamDuration(int examDuration) { this.examDuration = examDuration; }
    public int getDifficultyLevel() { return difficultyLevel; }
    public void setDifficultyLevel(int difficultyLevel) { this.difficultyLevel = difficultyLevel; }
    public List<String> getRequiredFeatures() { return requiredFeatures; }
    public List<Student> getStudents() { return students; }
    public TimeSlot getFixedTimeSlot() { return fixedTimeSlot; }
    public void setFixedTimeSlot(TimeSlot fixedTimeSlot) { this.fixedTimeSlot = fixedTimeSlot; }
}
