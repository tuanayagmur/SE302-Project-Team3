package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A student and the courses they take. */
public class Student {
    private final String id;
    private final List<Course> courses = new ArrayList<>();

    public Student(String id) {
        this.id = id;
    }
    void addCourse(Course course) {
        if (!courses.contains(course)) {
            courses.add(course);
        }
    }   

    public String getId() { return id; }
    public List<Course> getCourses() { return Collections.unmodifiableList(courses); }
}
