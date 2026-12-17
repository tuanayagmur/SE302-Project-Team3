package edu.ieu.se302.examscheduler.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;

class ScheduleControllerTest {

    private TimeSlot slot() {
        return new TimeSlot(LocalDate.of(2027, 1, 12), 2, LocalTime.of(11, 30), LocalTime.of(13, 30));
    }

    private ScheduledExam exam(int rooms) {
        Course course = new Course("SE302", 90);
        ScheduledExam exam = new ScheduledExam(course, slot());
        for (int i = 1; i <= rooms; i++) {
            Classroom room = new Classroom("M-20" + i, 2);
            ClassroomAllocation allocation = new ClassroomAllocation(room);
            Student student = new Student("Std_" + i);
            course.addStudent(student);
            allocation.addStudent(student);
            exam.addAllocation(allocation);
        }
        return exam;
    }

    @Test
    void examTextShowsTheRoomOrTheNumberOfRooms() {
        assertEquals("SE302\nM-201", ScheduleController.examText(exam(1)));
        assertEquals("SE302\n3 classrooms", ScheduleController.examText(exam(3)));
        assertEquals("SE302", ScheduleController.examText(exam(0)));
    }

    @Test
    void statusText() {
        assertEquals("12 exams · no rule violations · invigilators assigned",
                ScheduleController.statusText(12, 0, true));
        assertEquals("1 exam · 1 rule violation · no invigilators assigned",
                ScheduleController.statusText(1, 1, false));
        assertEquals("5 exams · 3 rule violations · no invigilators assigned",
                ScheduleController.statusText(5, 3, false));
    }

    @Test
    void missingData() {
        ExamPeriod period = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 15));
        assertEquals("Save the exam period first", ScheduleController.missingData(null, 3, 2));
        assertEquals("Import the courses first", ScheduleController.missingData(period, 0, 2));
        assertEquals("Import the classrooms first", ScheduleController.missingData(period, 3, 0));
        assertNull(ScheduleController.missingData(period, 3, 2));
    }

    @Test
    void daysAndSlotsOfTheCalendar() {
        ExamPeriod period = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 17));
        period.setExcludeWeekends(true);
        period.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        period.addDailySlot(LocalTime.of(11, 30), LocalTime.of(13, 30));
        period.addDailySlot(LocalTime.of(14, 0), LocalTime.of(16, 0));

        List<LocalDate> days = ScheduleController.examDays(period.getTimeSlots());
        assertEquals(5, days.size());
        assertEquals(LocalDate.of(2027, 1, 11), days.get(0));
        assertEquals(LocalDate.of(2027, 1, 15), days.get(4));
        assertEquals(3, ScheduleController.slotCount(period.getTimeSlots()));
    }

    @Test
    void slotText() {
        assertEquals("12.01.2027 slot 2 (11:30-13:30)", ScheduleController.slotText(slot()));
    }

    @Test
    void detailsShowTheRoomsStudentsAndInvigilators() {
        ScheduledExam exam = exam(2);
        exam.getAllocations().get(0).setInvigilators(List.of(new Invigilator("Ayse Demir")));
        String text = ScheduleController.detailsText(exam);

        assertTrue(text.startsWith("SE302, 11:30-13:00, 2 students"));
        assertTrue(text.contains("M-201: 1 of 2 seats"));
        assertTrue(text.contains("Invigilators: Ayse Demir"));
        assertTrue(text.contains("M-202: 1 of 2 seats"));
        assertTrue(text.contains("Students: Std_2"));
    }

    @Test
    void hasInvigilators() {
        ExamSchedule schedule = new ExamSchedule();
        ScheduledExam exam = exam(1);
        schedule.addExam(exam);
        assertFalse(ScheduleController.hasInvigilators(schedule));

        exam.getAllocations().get(0).setInvigilators(List.of(new Invigilator("Ayse Demir")));
        assertTrue(ScheduleController.hasInvigilators(schedule));
    }

    @Test
    void listViewsShowOneRowPerClassroomCourseOrStudent() {
        ExamSchedule schedule = new ExamSchedule();
        schedule.addExam(exam(2));
        String byRoom = ScheduleController.VIEWS.get(1);
        String byCourse = ScheduleController.VIEWS.get(2);
        String byStudent = ScheduleController.VIEWS.get(3);

        List<String[]> rooms = ScheduleController.listRows(schedule, byRoom);
        assertEquals(2, rooms.size());
        assertEquals("M-201", rooms.get(0)[0]);
        assertEquals("12.01.2027", rooms.get(0)[1]);
        assertEquals("11:30-13:00", rooms.get(0)[3]);

        List<String[]> courses = ScheduleController.listRows(schedule, byCourse);
        assertEquals(1, courses.size());
        assertEquals("M-201, M-202", courses.get(0)[4]);

        List<String[]> students = ScheduleController.listRows(schedule, byStudent);
        assertEquals(2, students.size());
        assertEquals("Std_2", students.get(1)[0]);
        assertEquals("M-202", students.get(1)[5]);
        assertEquals(ScheduleController.listHeaders(byStudent).length, students.get(0).length);
    }

    @Test
    void searchFindsCourseStudentAndClassroom() {
        ScheduledExam exam = exam(2);
        assertTrue(ScheduleController.matches(exam, "se302"));
        assertTrue(ScheduleController.matches(exam, "std_2"));
        assertTrue(ScheduleController.matches(exam, "m-202"));
        assertFalse(ScheduleController.matches(exam, "std_9"));
        assertTrue(ScheduleController.rowMatches(new String[] {"Std_1", "SE302"}, "se3"));
        assertFalse(ScheduleController.rowMatches(new String[] {"Std_1", "SE302"}, "ce215"));
    }

    @Test
    void studentsAreSeatedInTheChosenClassrooms() {
        ScheduledExam exam = exam(2);
        Classroom small = new Classroom("Z-01", 1);
        Classroom big = new Classroom("Z-02", 30);

        assertNull(ScheduleController.seatStudents(exam, List.of(small)));
        assertNull(ScheduleController.seatStudents(exam, List.of()));

        List<ClassroomAllocation> one = ScheduleController.seatStudents(exam, List.of(big));
        assertEquals(1, one.size());
        assertEquals(2, one.get(0).getStudentCount());

        List<ClassroomAllocation> two = ScheduleController.seatStudents(exam, List.of(small, big));
        assertEquals(2, two.size());
        assertEquals(1, two.get(0).getStudentCount());
        assertEquals(1, two.get(1).getStudentCount());
    }
}
