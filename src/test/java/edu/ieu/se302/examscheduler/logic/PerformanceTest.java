package edu.ieu.se302.examscheduler.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Student;

/** NFR 5 and NFR 6: schedules are created fast enough. */
class PerformanceTest {

    /**
     * Random data of the given size. Each student takes 5 courses, 4 of them on average from one of 20
     * departments, so the courses of a department share many students, as at a real university.
     */
    private static ExamSchedule generate(int nCourses, int nStudents, int nRooms, LocalDate last, long[] millis) {
        Random random = new Random(7);
        List<Course> courses = new ArrayList<>();
        for (int i = 0; i < nCourses; i++) {
            courses.add(new Course(String.format("Course_%03d", i), 90 + 30 * random.nextInt(2)));
        }
        int departments = Math.max(1, nCourses / 25);
        int perDepartment = nCourses / departments;
        for (int i = 0; i < nStudents; i++) {
            Student student = new Student(String.format("Std_%04d", i));
            int department = random.nextInt(departments);
            Set<Integer> chosen = new HashSet<>();
            while (chosen.size() < Math.min(5, nCourses)) {
                chosen.add(random.nextDouble() < 0.8
                        ? department * perDepartment + random.nextInt(perDepartment)
                        : random.nextInt(nCourses));
            }
            for (int c : chosen) {
                courses.get(c).addStudent(student);
            }
        }
        List<Classroom> rooms = new ArrayList<>();
        for (int i = 0; i < nRooms; i++) {
            rooms.add(new Classroom("Room_" + i, 30 + 10 * random.nextInt(10)));
        }
        ExamPeriod period = new ExamPeriod(LocalDate.of(2027, 1, 4), last);
        period.setExcludeWeekends(true);
        period.addDailySlot(LocalTime.of(9, 0), LocalTime.of(11, 0));
        period.addDailySlot(LocalTime.of(11, 30), LocalTime.of(13, 30));
        period.addDailySlot(LocalTime.of(14, 0), LocalTime.of(16, 0));
        period.addDailySlot(LocalTime.of(16, 30), LocalTime.of(18, 30));

        long start = System.nanoTime();
        ScheduleGenerator generator = new ScheduleGenerator(courses, rooms, period);
        assertTrue(generator.checkFeasibility().isEmpty(), generator.checkFeasibility().toString());
        ExamSchedule schedule = generator.generate();
        millis[0] = (System.nanoTime() - start) / 1_000_000;

        assertTrue(generator.getProblems().isEmpty(), generator.getProblems().toString());
        assertEquals(nCourses, schedule.getExams().size());
        assertTrue(new ScheduleValidator(period).validate(schedule).isEmpty());
        return schedule;
    }

    @Test
    void sampleSizeIsScheduledInLessThanFiveSeconds() {
        long[] millis = new long[1];
        generate(20, 250, 10, LocalDate.of(2027, 1, 22), millis);
        assertTrue(millis[0] < 5_000, "took " + millis[0] + " ms");
    }

    @Test
    void universitySizeIsScheduledInLessThanSixtySeconds() {
        long[] millis = new long[1];
        generate(500, 5000, 50, LocalDate.of(2027, 1, 29), millis);
        System.out.println("NFR 6: 500 courses, 5000 students, 50 classrooms scheduled in " + millis[0] + " ms");
        assertTrue(millis[0] < 60_000, "took " + millis[0] + " ms");
    }
}
