package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScheduleValidatorTest {

    // one day (Monday 11.01.2027) with five slots; the default changeover time is 30 minutes
    private final ExamPeriod period = new ExamPeriod(LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 11));
    private final List<TimeSlot> slots;
    private final ScheduleValidator validator = new ScheduleValidator(period);
    private final Student student = new Student("Std_ID_001");

    ScheduleValidatorTest() {
        period.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        period.addDailySlot(LocalTime.of(11, 10), LocalTime.of(13, 10));
        period.addDailySlot(LocalTime.of(14, 0), LocalTime.of(16, 0));
        period.addDailySlot(LocalTime.of(16, 30), LocalTime.of(18, 30));
        period.addDailySlot(LocalTime.of(19, 0), LocalTime.of(21, 0));
        slots = period.getTimeSlots();
    }

    private ScheduledExam exam(String code, int duration, int slot, Classroom room, Student... students) {
        Course course = new Course(code, duration);
        for (Student s : students) {
            course.addStudent(s);
        }
        ScheduledExam exam = new ScheduledExam(course, slots.get(slot));
        ClassroomAllocation allocation = new ClassroomAllocation(room);
        for (Student s : students) {
            allocation.addStudent(s);
        }
        exam.addAllocation(allocation);
        return exam;
    }

    private ExamSchedule schedule(ScheduledExam... exams) {
        ExamSchedule s = new ExamSchedule();
        for (ScheduledExam e : exams) {
            s.addExam(e);
        }
        return s;
    }

    @Test
    void validScheduleHasNoErrors() {
        ExamSchedule s = schedule(
                exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student),
                exam("CourseCode_02", 90, 2, new Classroom("Classroom_02", 40), student));
        assertTrue(validator.validate(s).isEmpty());
    }

    @Test
    void clashIsReportedOnce() {
        ExamSchedule s = schedule(
                exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student),
                exam("CourseCode_02", 90, 0, new Classroom("Classroom_02", 40), student));
        assertEquals(1, validator.validate(s).size());
    }

    @Test
    void backToBackIsReportedOnce() {
        ExamSchedule s = schedule(
                exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student),
                exam("CourseCode_02", 90, 1, new Classroom("Classroom_02", 40), student));
        assertEquals(1, validator.validate(s).size());
    }

    @Test
    void thirdExamOnOneDayIsReportedOnce() {
        ExamSchedule s = schedule(
                exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student),
                exam("CourseCode_02", 90, 2, new Classroom("Classroom_02", 40), student),
                exam("CourseCode_03", 90, 4, new Classroom("Classroom_03", 40), student));
        assertEquals(List.of("Std_ID_001 has 3 exams on 2027-01-11."), validator.validate(s));
    }

    @Test
    void changeoverTimeIsNeededInTheSameClassroom() {
        // the first exam ends at 11:00, the next one starts at 11:10 in the same room
        Classroom room = new Classroom("Classroom_01", 40);
        ExamSchedule s = schedule(
                exam("CourseCode_01", 120, 0, room, new Student("Std_ID_001")),
                exam("CourseCode_02", 90, 1, room, new Student("Std_ID_002")));
        assertEquals(1, validator.validate(s).size());
    }

    @Test
    void missingSeatsAndFeaturesAreReported() {
        Classroom room = new Classroom("Classroom_01", 40);
        ScheduledExam lab = exam("CourseCode_01", 90, 0, room, student);
        lab.getCourse().addRequiredFeature("computers");
        lab.getCourse().addStudent(new Student("Std_ID_002")); // enrolled but has no seat
        assertEquals(2, validator.validate(schedule(lab)).size());
    }

    @Test
    void moveIntoAClashIsRejected() {
        ScheduledExam first = exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student);
        ScheduledExam second = exam("CourseCode_02", 90, 2, new Classroom("Classroom_02", 40), student);
        validator.validate(schedule(first, second));

        assertEquals(1, validator.checkMove(second, slots.get(0)).size());
        assertEquals(slots.get(2), second.getTimeSlot()); // the exam itself is not moved
    }

    @Test
    void moveReportsOnlyItsOwnProblems() {
        // CourseCode_03 is already too long for its slot; moving CourseCode_01 has nothing to do with it
        ScheduledExam moved = exam("CourseCode_01", 90, 0, new Classroom("Classroom_01", 40), student);
        ScheduledExam tooLong = exam("CourseCode_03", 150, 4, new Classroom("Classroom_03", 40), new Student("Std_ID_009"));
        validator.validate(schedule(moved, tooLong));

        assertTrue(validator.checkMove(moved, slots.get(2)).isEmpty());
    }
}
