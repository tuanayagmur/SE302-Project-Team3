package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.storage.DataRepository;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns invigilators to classrooms in the exam schedule and saves the result.
 * If there are no invigilators, no assignments are made and the schedule stays as is.
 */
public class InvigilatorAssigner {

    private final DataRepository repository;

    // Tracks the exams assigned to each invigilator during this run
    private final Map<Invigilator, List<ScheduledExam>> assignedDuties = new HashMap<>();

    // Warning or info messages to return to the caller
    private final List<String> warnings = new ArrayList<>();

    private int studentsPerInvigilator;
    private int breakMinutes;
    private int maxDutiesPerDay;

    public InvigilatorAssigner(DataRepository repository) {
        this.repository = repository;
    }

    /**
     * Assigns invigilators to all classroom allocations in the schedule and saves it.
     * Overwrites any previous invigilator assignments.
     */
    public List<String> assign(ExamSchedule schedule) {
        assignedDuties.clear();
        warnings.clear();

        ExamPeriod period = repository.loadExamPeriod();
        if (period == null) {
            warnings.add("The exam period is not saved: invigilator assignment was skipped.");
            return new ArrayList<>(warnings);
        }

        studentsPerInvigilator = period.getStudentsPerInvigilator();
        breakMinutes = period.getInvigilatorBreak();
        maxDutiesPerDay = period.getMaxDutiesPerDay();

        List<Invigilator> invigilators = loadInvigilators();
        if (invigilators.isEmpty()) {
            warnings.add("No invigilators found: invigilator assignment was skipped.");
            return new ArrayList<>(warnings);
        }

        for (Invigilator inv : invigilators) {
            assignedDuties.put(inv, new ArrayList<>());
        }

        for (ScheduledExam exam : schedule.getExams()) {
            for (ClassroomAllocation allocation : exam.getAllocations()) {
                int needed = requiredInvigilatorCount(allocation.getStudentCount());

                List<Invigilator> candidates = new ArrayList<>();
                for (Invigilator inv : invigilators) {
                    if (isEligible(inv, exam)) {
                        candidates.add(inv);
                    }
                }

                List<Invigilator> chosen = pickLeastBusy(candidates, needed);
                if (candidates.size() < needed) {
                    addUnderstaffedWarning(exam, allocation, chosen.size(), needed);
                }

                allocation.setInvigilators(chosen);
                for (Invigilator inv : chosen) {
                    assignedDuties.get(inv).add(exam);
                }
            }
        }

        repository.saveSchedule(schedule);
        return new ArrayList<>(warnings);
    }

    // Minimum number of invigilators needed based on student count in the room
    private int requiredInvigilatorCount(int studentCount) {
        if (studentCount <= 0) {
            return 1;
        }
        return (int) Math.ceil((double) studentCount / studentsPerInvigilator);
    }

    // Checks slot availability, break gap, and daily duty limit
    private boolean isEligible(Invigilator invigilator, ScheduledExam exam) {
        if (!invigilator.isAvailable(exam.getTimeSlot())) {
            return false;
        }

        int dutiesOnSameDay = 0;
        for (ScheduledExam existing : assignedDuties.get(invigilator)) {
            if (!existing.getTimeSlot().getDate().equals(exam.getTimeSlot().getDate())) {
                continue;
            }
            dutiesOnSameDay++;
            if (hasBreakConflict(existing, exam)) {
                return false;
            }
        }

        return dutiesOnSameDay < maxDutiesPerDay;
    }

    // Checks whether two exams on the same day overlap or violate the required break time
    private boolean hasBreakConflict(ScheduledExam first, ScheduledExam second) {
        LocalTime firstEndWithBreak = first.getEndTime().plusMinutes(breakMinutes);
        LocalTime secondEndWithBreak = second.getEndTime().plusMinutes(breakMinutes);
        return first.getStartTime().isBefore(secondEndWithBreak)
                && second.getStartTime().isBefore(firstEndWithBreak);
    }

    // Picks the candidates with the fewest duties so far to keep the load balanced
    private List<Invigilator> pickLeastBusy(List<Invigilator> candidates, int limit) {
        List<Invigilator> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator
                .comparingInt((Invigilator inv) -> assignedDuties.get(inv).size())
                .thenComparing(Invigilator::getName));

        int count = Math.min(limit, sorted.size());
        return new ArrayList<>(sorted.subList(0, count));
    }

    private void addUnderstaffedWarning(ScheduledExam exam, ClassroomAllocation allocation, int assigned, int required) {
        warnings.add("Understaffed: " + exam.getCourse().getCode() + " in "
                + allocation.getClassroom().getName() + " at " + exam.getTimeSlot()
                + " has " + assigned + " of " + required + " required invigilators.");
    }

    private List<Invigilator> loadInvigilators() {
        List<Invigilator> list = new ArrayList<>();
        for (Object item : repository.loadCurrentData(FileType.INVIGILATORS)) {
            list.add((Invigilator) item);
        }
        return list;
    }
}