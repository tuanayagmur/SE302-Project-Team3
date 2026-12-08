package edu.ieu.se302.examscheduler.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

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


    /** Two time slots are equal if they are on the same day and have the same slot number and times. */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TimeSlot)) return false;
        TimeSlot other = (TimeSlot) o;
        return slotNumber == other.slotNumber
                && date.equals(other.date)
                && startTime.equals(other.startTime)
                && endTime.equals(other.endTime);
    }

    @Override
    public int hashCode() {
        return Objects.hash(date, slotNumber, startTime, endTime);
    }

    @Override
    public String toString() {
        return date + " slot " + slotNumber + " (" + startTime + "-" + endTime + ")";
    }
}

