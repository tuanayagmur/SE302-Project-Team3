package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A staff member who supervises exams (optional, FR 14, 15). */
public class Invigilator {
    private final String name;
    private final List<TimeSlot> unavailableTimeSlots = new ArrayList<>();

    public Invigilator(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Invigilator name cannot be empty");
        }
        this.name = name;
    }

    public boolean isAvailable(TimeSlot slot) {
        return !unavailableTimeSlots.contains(slot);
    }

    public void addUnavailableTimeSlot(TimeSlot slot) {
        if (!unavailableTimeSlots.contains(slot)) {
            unavailableTimeSlots.add(slot);
        }
    }

    public String getName() { return name; }
    public List<TimeSlot> getUnavailableTimeSlots() { return Collections.unmodifiableList(unavailableTimeSlots); }
}
