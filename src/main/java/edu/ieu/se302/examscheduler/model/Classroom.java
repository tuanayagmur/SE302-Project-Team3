package edu.ieu.se302.examscheduler.model;

import java.util.ArrayList;
import java.util.List;

/** A classroom with its capacity and features. */
public class Classroom {
    private final String name;
    private int capacity;
    private final List<String> features = new ArrayList<>();
    private final List<TimeSlot> unavailableTimeSlots = new ArrayList<>();

    public Classroom(String name, int capacity) {
        this.name = name;
        this.capacity = capacity;
    }

    public boolean hasFeature(String feature) {
        return features.contains(feature);
    }

    public boolean isAvailable(TimeSlot slot) {
        return !unavailableTimeSlots.contains(slot);
    }

    public void addFeature(String feature) { features.add(feature); }
    public void addUnavailableTimeSlot(TimeSlot slot) { unavailableTimeSlots.add(slot); }

    public String getName() { return name; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public List<String> getFeatures() { return features; }
    public List<TimeSlot> getUnavailableTimeSlots() { return unavailableTimeSlots; }
}
