package edu.ieu.se302.examscheduler.logic;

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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Creates the exam schedule (FR 7, 8, 28-39, 50-52).
 * Step 1 checks if a schedule is possible, step 2 orders the courses,
 * step 3 places each exam in a time slot, step 4 chooses its classrooms
 * and step 5 moves a blocking exam when a course has no valid slot.
 */
public class ScheduleGenerator {

    private final List<Course> courses;
    private final List<Classroom> classrooms;
    private final ExamPeriod period;
    private final List<String> problems = new ArrayList<>(); // courses that could not be scheduled
    private final Map<Student, List<ScheduledExam>> examsOf = new HashMap<>(); // placed exams of each student
    private final Map<Classroom, List<ScheduledExam>> examsIn = new HashMap<>(); // placed exams in each classroom
    private final List<ScheduledExam> placed = new ArrayList<>();

    public ScheduleGenerator(List<Course> courses, List<Classroom> classrooms, ExamPeriod period) {
        this.courses = courses;
        this.classrooms = classrooms;
        this.period = period;
    }

    /** Step 1: returns the problems that make a schedule impossible; empty if there are none. */
    public List<String> checkFeasibility() {
        List<String> errors = new ArrayList<>();

        List<TimeSlot> slots = period.getTimeSlots();
        if (slots.isEmpty()) {
            errors.add("The exam period has no time slots.");
            return errors;
        }

        // FR 50: enough seats in the classrooms that have the features the course needs
        for (Course course : courses) {
            int capacity = suitableCapacity(course);
            if (course.getStudentCount() > capacity) {
                errors.add(course.getCode() + " has " + course.getStudentCount()
                        + " students but the suitable classrooms have only " + capacity + " seats.");
            }
        }

        // FR 51: every exam fits in at least one time slot
        int longestSlot = 0;
        for (TimeSlot slot : slots) {
            longestSlot = Math.max(longestSlot, slot.getLength());
        }
        for (Course course : courses) {
            if (course.getExamDuration() > longestSlot) {
                errors.add(course.getCode() + " lasts " + course.getExamDuration()
                        + " minutes, which is longer than every time slot.");
            }
        }

        // FR 52: a student has at most 2 exams per day and none back-to-back,
        // so a day with 1 or 2 slots can hold only 1 of their exams
        Map<LocalDate, Integer> slotsPerDay = new TreeMap<>();
        for (TimeSlot slot : slots) {
            slotsPerDay.merge(slot.getDate(), 1, Integer::sum);
        }
        int examsPossible = 0;
        for (int count : slotsPerDay.values()) {
            examsPossible += count >= 3 ? 2 : 1;
        }
        Student busiest = null;
        for (Course course : courses) {
            for (Student student : course.getStudents()) {
                if (busiest == null || student.getCourses().size() > busiest.getCourses().size()) {
                    busiest = student;
                }
            }
        }
        // FR 52: the minimum number of exam days, for the number of time slots per day of this period
        int slotsADay = 0;
        for (int count : slotsPerDay.values()) {
            slotsADay = Math.max(slotsADay, count);
        }
        if (busiest != null && busiest.getCourses().size() > examsPossible) {
            int perDay = slotsADay >= 3 ? 2 : 1;
            int daysNeeded = (busiest.getCourses().size() + perDay - 1) / perDay;
            errors.add("The exam period is too short: " + busiest.getId() + " has "
                    + busiest.getCourses().size() + " exams, but the exam days allow at most "
                    + examsPossible + " exams per student. With " + slotsADay
                    + " time slots per day, at least " + daysNeeded + " exam days are needed.");
        } else {
            // Courses that all share students with each other can never be at the same time or
            // in consecutive slots, so a day with n slots holds at most (n + 1) / 2 of them.
            List<Course> group = sharingGroup();
            int groupPossible = 0;
            for (int count : slotsPerDay.values()) {
                groupPossible += (count + 1) / 2;
            }
            if (group.size() > groupPossible) {
                int perDay = (slotsADay + 1) / 2;
                int daysNeeded = (group.size() + perDay - 1) / perDay;
                errors.add("The exam period is too short: " + group.size()
                        + " courses all share students with each other, but the exam days allow at most "
                        + groupPossible + " of them. With " + slotsADay + " time slots per day, at least "
                        + daysNeeded + " exam days are needed.");
            }
        }

        return errors;
    }

    // A large group of courses in which every two courses share a student (found greedily)
    private List<Course> sharingGroup() {
        List<Course> sorted = new ArrayList<>(courses);
        sorted.sort((a, b) -> Integer.compare(countConflicts(b), countConflicts(a)));
        List<Course> group = new ArrayList<>();
        for (Course course : sorted) {
            boolean sharesWithAll = true;
            for (Course other : group) {
                if (!shareStudent(course, other)) {
                    sharesWithAll = false;
                    break;
                }
            }
            if (sharesWithAll) {
                group.add(course);
            }
        }
        return group;
    }

    private boolean shareStudent(Course a, Course b) {
        for (Student student : a.getStudents()) {
            if (student.getCourses().contains(b)) {
                return true;
            }
        }
        return false;
    }

    /** Step 2: fixed exams first, then most conflicts, then most students, then course code. */
    public List<Course> orderCourses() {
        // count the conflicts once, not again in every comparison
        Map<Course, Integer> conflicts = new HashMap<>();
        for (Course course : courses) {
            conflicts.put(course, countConflicts(course));
        }
        List<Course> ordered = new ArrayList<>(courses);
        ordered.sort((a, b) -> {
            boolean aFixed = a.getFixedTimeSlot() != null;
            boolean bFixed = b.getFixedTimeSlot() != null;
            if (aFixed != bFixed) {
                return aFixed ? -1 : 1;
            }
            int byConflicts = Integer.compare(conflicts.get(b), conflicts.get(a));
            if (byConflicts != 0) {
                return byConflicts;
            }
            int byStudents = Integer.compare(b.getStudentCount(), a.getStudentCount());
            if (byStudents != 0) {
                return byStudents;
            }
            return a.getCode().compareTo(b.getCode());
        });
        return ordered;
    }

    private int suitableCapacity(Course course) {
        int capacity = 0;
        for (Classroom room : classrooms) {
            boolean suitable = true;
            for (String feature : course.getRequiredFeatures()) {
                if (!room.hasFeature(feature)) {
                    suitable = false;
                }
            }
            if (suitable) {
                capacity += room.getCapacity();
            }
        }
        return capacity;
    }

    /**
     * Step 3: places the courses in the order of step 2, each in the valid slot with the lowest cost.
     * If a course has no valid slot, one exam that blocks it is moved to another slot (step 5).
     * Courses that still cannot be placed are left out and listed in getProblems().
     */
    public ExamSchedule generate() {
        problems.clear();
        examsOf.clear();
        examsIn.clear();
        placed.clear();

        for (Course course : orderCourses()) {
            // the user can cancel Generate; the screen then keeps the old schedule (FR 53)
            if (Thread.currentThread().isInterrupted()) {
                problems.add("Generate was cancelled.");
                break;
            }
            TimeSlot best;
            if (course.getFixedTimeSlot() != null) {
                // FR 9: a fixed exam stays in its slot, but only if the slot keeps the hard rules
                best = course.getFixedTimeSlot();
                if (!isValidSlot(course, best) || chooseClassrooms(course, best) == null) {
                    problems.add(course.getCode() + " could not be scheduled: its fixed time slot "
                            + best + " breaks a rule.");
                    continue;
                }
            } else {
                best = bestSlot(course);
            }
            if (best != null) {
                place(course, best);
            } else if (!placeByMoving(course)) {
                problems.add(course.getCode() + " could not be scheduled: there is no valid time slot.");
            }
        }

        ExamSchedule schedule = new ExamSchedule();
        for (ScheduledExam exam : placed) {
            schedule.addExam(exam);
        }
        return schedule;
    }

    // The valid slot with the lowest cost; a slot is only valid if classrooms can also be found (step 4)
    private TimeSlot bestSlot(Course course) {
        TimeSlot best = null;
        int bestCost = Integer.MAX_VALUE;
        for (TimeSlot slot : period.getTimeSlots()) {
            if (!isValidSlot(course, slot) || chooseClassrooms(course, slot) == null) {
                continue;
            }
            int cost = cost(course, slot);
            if (cost < bestCost) {
                best = slot;
                bestCost = cost;
            }
        }
        return best;
    }

    /*
     * Step 5: for each slot, if exactly one exam of the course's students on that day blocks it,
     * that exam is moved to its own best slot and the course takes the freed slot.
     * If this does not work, everything is put back as it was.
     */
    private boolean placeByMoving(Course course) {
        for (TimeSlot slot : period.getTimeSlots()) {
            if (slot.getLength() < course.getExamDuration()) {
                continue;
            }
            List<ScheduledExam> blockers = new ArrayList<>();
            for (Student student : course.getStudents()) {
                for (ScheduledExam other : examsOf.getOrDefault(student, List.of())) {
                    if (other.getTimeSlot().getDate().equals(slot.getDate()) && !blockers.contains(other)) {
                        blockers.add(other);
                    }
                }
            }
            // a fixed exam is never moved (FR 9)
            if (blockers.size() != 1 || blockers.get(0).getCourse().getFixedTimeSlot() != null) {
                continue;
            }
            ScheduledExam blocker = blockers.get(0);
            unplace(blocker);
            if (isValidSlot(course, slot) && chooseClassrooms(course, slot) != null) {
                ScheduledExam exam = place(course, slot);
                TimeSlot newSlot = bestSlot(blocker.getCourse());
                if (newSlot != null) {
                    place(blocker.getCourse(), newSlot);
                    return true;
                }
                unplace(exam);
            }
            place(blocker.getCourse(), blocker.getTimeSlot()); // put the blocker back
        }
        return false;
    }

    private ScheduledExam place(Course course, TimeSlot slot) {
        ScheduledExam exam = new ScheduledExam(course, slot);
        List<Classroom> rooms = chooseClassrooms(course, slot);
        seatStudents(exam, rooms);
        placed.add(exam);
        for (Student student : course.getStudents()) {
            examsOf.computeIfAbsent(student, k -> new ArrayList<>()).add(exam);
        }
        for (Classroom room : rooms) {
            examsIn.computeIfAbsent(room, k -> new ArrayList<>()).add(exam);
        }
        return exam;
    }

    private void unplace(ScheduledExam exam) {
        placed.remove(exam);
        for (Student student : exam.getStudents()) {
            examsOf.getOrDefault(student, new ArrayList<>()).remove(exam);
        }
        for (ClassroomAllocation allocation : exam.getAllocations()) {
            examsIn.getOrDefault(allocation.getClassroom(), new ArrayList<>()).remove(exam);
        }
    }

    public List<String> getProblems() {
        return problems;
    }

    // Hard rules 1-4 for the students of the course
    private boolean isValidSlot(Course course, TimeSlot slot) {
        if (slot.getLength() < course.getExamDuration()) {
            return false;
        }
        for (Student student : course.getStudents()) {
            int sameDay = 0;
            for (ScheduledExam other : examsOf.getOrDefault(student, List.of())) {
                TimeSlot t = other.getTimeSlot();
                if (t.equals(slot)) {
                    return false;
                }
                if (t.getDate().equals(slot.getDate())) {
                    sameDay++;
                    if (Math.abs(t.getSlotNumber() - slot.getSlotNumber()) == 1) {
                        return false;
                    }
                }
            }
            if (sameDay >= 2) {
                return false;
            }
        }
        return true;
    }

    /*
     * Step 4: classrooms that are free in the slot, available and have the needed features.
     * Rooms with features the course does not need (e.g. computer labs) are used only if
     * the other rooms are not enough (FR 39). Returns null if the students do not fit.
     */
    private List<Classroom> chooseClassrooms(Course course, TimeSlot slot) {
        List<Classroom> free = new ArrayList<>();
        List<Classroom> plain = new ArrayList<>();
        for (Classroom room : classrooms) {
            if (room.isAvailable(slot) && hasFeatures(room, course) && !isUsed(room, course, slot)) {
                free.add(room);
                if (course.getRequiredFeatures().containsAll(room.getFeatures())) {
                    plain.add(room);
                }
            }
        }
        List<Classroom> chosen = fit(plain, course.getStudentCount());
        return chosen != null ? chosen : fit(free, course.getStudentCount());
    }

    /*
     * The smallest room that is large enough is chosen; if no room is large enough,
     * the largest rooms are taken until all n students fit (FR 33). Returns null if they do not fit.
     */
    private List<Classroom> fit(List<Classroom> rooms, int n) {
        List<Classroom> free = new ArrayList<>(rooms);

        Classroom smallest = null;
        for (Classroom room : free) {
            if (room.getCapacity() >= n && (smallest == null || room.getCapacity() < smallest.getCapacity())) {
                smallest = room;
            }
        }
        if (smallest != null) {
            return List.of(smallest);
        }

        free.sort(Comparator.comparingInt(Classroom::getCapacity).reversed());
        List<Classroom> chosen = new ArrayList<>();
        int seats = 0;
        for (Classroom room : free) {
            chosen.add(room);
            seats += room.getCapacity();
            if (seats >= n) {
                return chosen;
            }
        }
        return null;
    }

    private boolean hasFeatures(Classroom room, Course course) {
        for (String feature : course.getRequiredFeatures()) {
            if (!room.hasFeature(feature)) {
                return false;
            }
        }
        return true;
    }

    // A room is used if another exam in it is less than the changeover time away (FR 35, 36)
    private boolean isUsed(Classroom room, Course course, TimeSlot slot) {
        LocalTime start = slot.getStartTime();
        LocalTime end = start.plusMinutes(course.getExamDuration());
        int changeover = period.getChangeoverTime();
        for (ScheduledExam other : examsIn.getOrDefault(room, List.of())) {
            if (!other.getTimeSlot().getDate().equals(slot.getDate())) {
                continue;
            }
            if (start.isBefore(other.getEndTime().plusMinutes(changeover))
                    && other.getStartTime().isBefore(end.plusMinutes(changeover))) {
                return true;
            }
        }
        return false;
    }

    // Students are sorted by ID and seated in the chosen rooms in order (FR 34)
    private void seatStudents(ScheduledExam exam, List<Classroom> rooms) {
        List<Student> students = new ArrayList<>(exam.getStudents());
        students.sort(Comparator.comparing(Student::getId));
        int next = 0;
        for (Classroom room : rooms) {
            ClassroomAllocation allocation = new ClassroomAllocation(room);
            while (next < students.size() && !allocation.isFull()) {
                allocation.addStudent(students.get(next));
                next++;
            }
            exam.addAllocation(allocation);
        }
    }

    /*
     * Soft rules: each student who already has an exam on that day adds 1 (FR 41);
     * two difficult exams of a student on the same or the next day add 3 (FR 13).
     */
    private int cost(Course course, TimeSlot slot) {
        boolean difficult = course.getDifficultyLevel() == 3;
        int cost = 0;
        for (Student student : course.getStudents()) {
            for (ScheduledExam other : examsOf.getOrDefault(student, List.of())) {
                LocalDate otherDay = other.getTimeSlot().getDate();
                if (otherDay.equals(slot.getDate())) {
                    cost += 1;
                }
                long daysApart = Math.abs(otherDay.toEpochDay() - slot.getDate().toEpochDay());
                if (difficult && other.getCourse().getDifficultyLevel() == 3 && daysApart <= 1) {
                    cost += 3;
                }
            }
        }
        return cost;
    }

    /** Two courses conflict if they share at least one student. */
    int countConflicts(Course course) {
        Set<Course> conflicting = new HashSet<>();
        for (Student student : course.getStudents()) {
            conflicting.addAll(student.getCourses());
        }
        conflicting.remove(course);
        return conflicting.size();
    }
}
