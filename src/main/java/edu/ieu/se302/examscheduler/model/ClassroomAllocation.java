package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.List;

/** One classroom of an exam and the students seated in it (FR 33, 34). */
public class ClassroomAllocation {
    private final Classroom classroom;
    private final List<Student> students = new ArrayList<>();
    private final List<Invigilator> invigilators = new ArrayList<>();

    public ClassroomAllocation(Classroom classroom) {
        this.classroom = classroom;
    }

    public void addStudent(Student student) { students.add(student); }

    public int getStudentCount() { return students.size(); }

    public boolean isFull() { return students.size() >= classroom.getCapacity(); }

    public void setInvigilators(List<Invigilator> list) {
        invigilators.clear();
        invigilators.addAll(list);
    }

    public Classroom getClassroom() { return classroom; }
    public List<Student> getStudents() { return students; }
    public List<Invigilator> getInvigilators() { return invigilators; }
}
