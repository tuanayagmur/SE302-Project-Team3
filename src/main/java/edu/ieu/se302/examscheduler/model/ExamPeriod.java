package edu.ieu.se302.examscheduler.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The exam days, their time slots and the period settings (FR 4). */
public class ExamPeriod {
    private LocalDate startDate;
    private LocalDate endDate;
    private final List<LocalDate> daysWithoutExams = new ArrayList<>();
    private final List<TimeSlot> timeSlots = new ArrayList<>();

    private int changeoverTime = 30;
    private int defaultExamDuration = 120;
    private int studentsPerInvigilator = 40;
    private int maxDutiesPerDay = 3;
    private int invigilatorBreak = 30;

    public ExamPeriod(LocalDate startDate, LocalDate endDate) {
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public void addTimeSlot(TimeSlot slot) { timeSlots.add(slot); }
    public List<TimeSlot> getTimeSlots() { return timeSlots; }

    public void addDayWithoutExams(LocalDate day) { daysWithoutExams.add(day); }
    public List<LocalDate> getDaysWithoutExams() { return daysWithoutExams; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public int getChangeoverTime() { return changeoverTime; }
    public void setChangeoverTime(int changeoverTime) { this.changeoverTime = changeoverTime; }
    public int getDefaultExamDuration() { return defaultExamDuration; }
    public void setDefaultExamDuration(int defaultExamDuration) { this.defaultExamDuration = defaultExamDuration; }
    public int getStudentsPerInvigilator() { return studentsPerInvigilator; }
    public void setStudentsPerInvigilator(int studentsPerInvigilator) { this.studentsPerInvigilator = studentsPerInvigilator; }
    public int getMaxDutiesPerDay() { return maxDutiesPerDay; }
    public void setMaxDutiesPerDay(int maxDutiesPerDay) { this.maxDutiesPerDay = maxDutiesPerDay; }
    public int getInvigilatorBreak() { return invigilatorBreak; }
    public void setInvigilatorBreak(int invigilatorBreak) { this.invigilatorBreak = invigilatorBreak; }
}
