package edu.ieu.se302.examscheduler.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/** One time interval on one exam day. */
public class TimeSlot {
    private final LocalDate date;
    private final int slotNumber;
    private final LocalTime startTime;
    private final LocalTime endTime;

    public TimeSlot(LocalDate date, int slotNumber, LocalTime startTime, LocalTime endTime) {
        this.date = date;
        this.slotNumber = slotNumber;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    /** Length of the slot in minutes. */
    public int getLength() {
        return (int) Duration.between(startTime, endTime).toMinutes();
    }

    public LocalDate getDate() { return date; }
    public int getSlotNumber() { return slotNumber; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
}
