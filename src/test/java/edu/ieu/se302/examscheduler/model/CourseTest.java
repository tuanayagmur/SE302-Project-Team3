package edu.ieu.se302.examscheduler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CourseTest {

    @Test
    void addingStudentUpdatesBothSides() {
        Course course = new Course("CourseCode_01", 90);
        Student student = new Student("Std_ID_001");
        course.addStudent(student);
        assertEquals(1, course.getStudentCount());
        assertTrue(student.getCourses().contains(course));
    }

    @Test
    void studentIsAddedOnce() {
        Course course = new Course("CourseCode_01", 90);
        Student student = new Student("Std_ID_001");
        course.addStudent(student);
        course.addStudent(student);
        assertEquals(1, course.getStudentCount());
        assertEquals(1, student.getCourses().size());
    }

    @Test
    void difficultyMustBeBetween1And3() {
        Course course = new Course("CourseCode_01", 90);
        assertThrows(IllegalArgumentException.class, () -> course.setDifficultyLevel(4));
    }

    @Test
    void durationMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new Course("CourseCode_01", 0));
    }
}
