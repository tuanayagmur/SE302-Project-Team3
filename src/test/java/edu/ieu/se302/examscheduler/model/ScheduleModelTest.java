package edu.ieu.se302.examscheduler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScheduleModelTest {

    // 11.01.2027 is a Monday, 17.01.2027 is a Sunday
    private ExamPeriod period() {
        ExamPeriod p = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 17));
        p.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        p.addDailySlot(LocalTime.of(11, 30), LocalTime.of(13, 30));
        return p;
    }

    @Test
    void timeSlotsAreCreatedForWeekdaysOnly() {
        List<TimeSlot> slots = period().getTimeSlots();
        assertEquals(5 * 2, slots.size());
    }

    @Test
    void daysWithoutExamsAreSkipped() {
        ExamPeriod p = period();
        p.addDayWithoutExams(LocalDate.of(2027, 1, 13));
        assertEquals(4 * 2, p.getTimeSlots().size());
    }

    @Test
    void periodCannotEndBeforeItStarts() {
        assertThrows(IllegalArgumentException.class,
                () -> new ExamPeriod(LocalDate.of(2027, 1, 17), LocalDate.of(2027, 1, 11)));
    }

    @Test
    void fullClassroomTakesNoMoreStudents() {
        ClassroomAllocation allocation = new ClassroomAllocation(new Classroom("Classroom_01", 1));
        allocation.addStudent(new Student("Std_ID_001"));
        assertTrue(allocation.isFull());
        assertThrows(IllegalStateException.class, () -> allocation.addStudent(new Student("Std_ID_002")));
    }

    @Test
    void examEndsAfterItsDuration() {
        Course course = new Course("CourseCode_01", 90);
        ScheduledExam exam = new ScheduledExam(course, period().getTimeSlots().get(0));
        assertEquals(LocalTime.of(10, 30), exam.getEndTime());
    }

    @Test
    void studentExamsAreFoundAndStatusChanges() {
        Student student = new Student("Std_ID_001");
        Course course = new Course("CourseCode_01", 90);
        course.addStudent(student);
        ExamSchedule schedule = new ExamSchedule();
        schedule.addExam(new ScheduledExam(course, period().getTimeSlots().get(0)));

        assertEquals(1, schedule.getExamsOf(student).size());
        schedule.markOutdated();
        assertEquals(ScheduleStatus.OUTDATED, schedule.getStatus());
        schedule.markValid();
        assertEquals(ScheduleStatus.VALID, schedule.getStatus());
    }
}
