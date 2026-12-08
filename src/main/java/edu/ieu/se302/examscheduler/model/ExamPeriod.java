package edu.ieu.se302.examscheduler.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The exam days, their time slots and the period settings (FR 4). */
public class ExamPeriod {
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean excludeWeekends = true;
    private final List<LocalDate> daysWithoutExams = new ArrayList<>();
    private final List<LocalTime> slotStartTimes = new ArrayList<>();
    private final List<LocalTime> slotEndTimes = new ArrayList<>();

    private int changeoverTime = 30;
    private int defaultExamDuration = 120;
    private int studentsPerInvigilator = 40;
    private int maxDutiesPerDay = 3;
    private int invigilatorBreak = 30;

    public ExamPeriod(LocalDate startDate, LocalDate endDate) {
        setDates(startDate, endDate);
    }

    /** Adds a time slot that is used on every exam day, e.g. 09:00-11:00. */
    public void addDailySlot(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("A time slot must end after it starts");
        }
        slotStartTimes.add(start);
        slotEndTimes.add(end);
    }

    /** Creates the time slots of all exam days, without weekends and days without exams. */
    public List<TimeSlot> getTimeSlots() {
        List<TimeSlot> slots = new ArrayList<>();
        for (LocalDate day = startDate; !day.isAfter(endDate); day = day.plusDays(1)) {
            if (!isExamDay(day)) {
                continue;
            }
            for (int i = 0; i < slotStartTimes.size(); i++) {
                slots.add(new TimeSlot(day, i + 1, slotStartTimes.get(i), slotEndTimes.get(i)));
            }
        }
        return slots;
    }

    public boolean isExamDay(LocalDate day) {
        boolean weekend = day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
        return !(excludeWeekends && weekend) && !daysWithoutExams.contains(day);
    }

    public void addDayWithoutExams(LocalDate day) {
        if (!daysWithoutExams.contains(day)) {
            daysWithoutExams.add(day);
        }
    }
    public List<LocalDate> getDaysWithoutExams() { return Collections.unmodifiableList(daysWithoutExams); }

    public void setDates(LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("The exam period cannot end before it starts");
        }
        this.startDate = startDate;
        this.endDate = endDate;
    }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public boolean isExcludeWeekends() { return excludeWeekends; }
    public void setExcludeWeekends(boolean excludeWeekends) { this.excludeWeekends = excludeWeekends; }

    public int getChangeoverTime() { return changeoverTime; }
    public void setChangeoverTime(int changeoverTime) { this.changeoverTime = positive(changeoverTime); }
    public int getDefaultExamDuration() { return defaultExamDuration; }
    public void setDefaultExamDuration(int defaultExamDuration) { this.defaultExamDuration = positive(defaultExamDuration); }
    public int getStudentsPerInvigilator() { return studentsPerInvigilator; }
    public void setStudentsPerInvigilator(int studentsPerInvigilator) { this.studentsPerInvigilator = positive(studentsPerInvigilator); }
    public int getMaxDutiesPerDay() { return maxDutiesPerDay; }
    public void setMaxDutiesPerDay(int maxDutiesPerDay) { this.maxDutiesPerDay = positive(maxDutiesPerDay); }
    public int getInvigilatorBreak() { return invigilatorBreak; }
    public void setInvigilatorBreak(int invigilatorBreak) { this.invigilatorBreak = positive(invigilatorBreak); }

    private static int positive(int value) {
        if (value <= 0) {
            throw new IllegalArgumentException("Value must be positive: " + value);
        }
        return value;
    }
}
