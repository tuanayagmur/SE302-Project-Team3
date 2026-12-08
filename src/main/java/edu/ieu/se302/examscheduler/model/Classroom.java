package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A classroom with its capacity and features. */
public class Classroom {
    private final String name;
    private int capacity;
    private final List<String> features = new ArrayList<>();
    private final List<TimeSlot> unavailableTimeSlots = new ArrayList<>();

    public Classroom(String name, int capacity) {
        if (name == null || name.isBlank()) {
        throw new IllegalArgumentException("Classroom name cannot be empty");
        }
        this.name = name;
        setCapacity(capacity);
    }

    public boolean hasFeature(String feature) {
        return features.contains(feature);
    }

    public boolean isAvailable(TimeSlot slot) {
        return !unavailableTimeSlots.contains(slot);
    }

    public void addFeature(String feature) {
        if (!features.contains(feature)) {
            features.add(feature);
        }
    }
    public void addUnavailableTimeSlot(TimeSlot slot) { unavailableTimeSlots.add(slot); }

    public String getName() { return name; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
    }
    public List<String> getFeatures() { return Collections.unmodifiableList(features); }
    public List<TimeSlot> getUnavailableTimeSlots() { return Collections.unmodifiableList(unavailableTimeSlots); }
}
