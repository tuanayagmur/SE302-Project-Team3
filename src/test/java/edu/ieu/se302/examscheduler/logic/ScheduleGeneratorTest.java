package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.Student;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScheduleGeneratorTest {

    // 11.01.2027 is a Monday
    private ExamPeriod period(int days, int slotsPerDay) {
        ExamPeriod p = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 10 + days));
        for (int i = 0; i < slotsPerDay; i++) {
            LocalTime start = LocalTime.of(9, 0).plusHours(3L * i);
            p.addDailySlot(start, start.plusHours(2));
        }
        return p;
    }

    private Course course(String code, int students) {
        Course c = new Course(code, 90);
        for (int i = 0; i < students; i++) {
            c.addStudent(new Student(code + "_" + i));
        }
        return c;
    }

    @Test
    void validDataHasNoErrors() {
        List<Course> courses = List.of(course("CourseCode_01", 30));
        List<Classroom> rooms = List.of(new Classroom("Classroom_01", 40));
        assertTrue(new ScheduleGenerator(courses, rooms, period(5, 3)).checkFeasibility().isEmpty());
    }

    @Test
    void onlyClassroomsWithRequiredFeaturesAreCounted() {
        Course lab = course("CourseCode_01", 30);
        lab.addRequiredFeature("computers");
        Classroom normal = new Classroom("Classroom_01", 50);
        Classroom computerLab = new Classroom("Classroom_02", 20);
        computerLab.addFeature("computers");

        List<String> errors = new ScheduleGenerator(List.of(lab), List.of(normal, computerLab), period(5, 3))
                .checkFeasibility();
        assertEquals(1, errors.size());
    }

    @Test
    void examLongerThanEverySlotIsReported() {
        Course longExam = new Course("CourseCode_01", 180);
        List<String> errors = new ScheduleGenerator(List.of(longExam),
                List.of(new Classroom("Classroom_01", 40)), period(5, 3)).checkFeasibility();
        assertEquals(1, errors.size());
    }

    @Test
    void twoSlotsPerDayAllowOnlyOneExamPerStudent() {
        // 3 exams, 2 days with 2 slots: no back-to-back exams, so only 2 exams fit
        Student student = new Student("Std_ID_001");
        List<Course> courses = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            Course c = new Course("CourseCode_0" + i, 90);
            c.addStudent(student);
            courses.add(c);
        }
        List<String> errors = new ScheduleGenerator(courses,
                List.of(new Classroom("Classroom_01", 40)), period(2, 2)).checkFeasibility();
        assertEquals(1, errors.size());
    }

    @Test
    void emptyPeriodGivesOneClearError() {
        ExamPeriod weekend = new ExamPeriod(LocalDate.of(2027, 1, 16), LocalDate.of(2027, 1, 17));
        weekend.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        List<String> errors = new ScheduleGenerator(List.of(course("CourseCode_01", 5)),
                List.of(new Classroom("Classroom_01", 40)), weekend).checkFeasibility();
        assertEquals(List.of("The exam period has no time slots."), errors);
    }

    @Test
    void coursesAreOrderedFromHardestToEasiest() {
        Student shared = new Student("Std_ID_001");
        Course a = course("CourseCode_01", 10);
        Course b = course("CourseCode_02", 50);
        Course c = course("CourseCode_03", 10);
        Course fixed = course("CourseCode_04", 1);
        a.addStudent(shared);
        c.addStudent(shared);
        fixed.setFixedTimeSlot(period(1, 1).getTimeSlots().get(0));

        List<Course> ordered = new ScheduleGenerator(List.of(a, b, c, fixed), List.of(),
                period(5, 3)).orderCourses();
        // fixed first; a and c have one conflict each (a before c by code); b has none
        assertEquals(List.of(fixed, a, c, b), ordered);
    }
}
