package edu.ieu.se302.examscheduler.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class ClassroomTest {

    private TimeSlot slot() {
        return new TimeSlot(LocalDate.of(2027, 1, 12), 1, LocalTime.of(9, 0), LocalTime.of(11, 0));
    }

    @Test
    void hasFeature() {
        Classroom lab = new Classroom("Lab_01", 30);
        lab.addFeature("Computers");
        assertTrue(lab.hasFeature("Computers"));
        assertFalse(lab.hasFeature("Projector"));
    }

    @Test
    void notAvailableInMarkedSlot() {
        Classroom room = new Classroom("Classroom_01", 40);
        room.addUnavailableTimeSlot(slot());
        // a different object with the same date and time, e.g. loaded from the database
        assertFalse(room.isAvailable(slot()));
    }

    @Test
    void availableInOtherSlot() {
        Classroom room = new Classroom("Classroom_01", 40);
        room.addUnavailableTimeSlot(slot());
        TimeSlot other = new TimeSlot(LocalDate.of(2027, 1, 12), 2, LocalTime.of(11, 30), LocalTime.of(13, 30));
        assertTrue(room.isAvailable(other));
    }

    @Test
    void capacityMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new Classroom("Classroom_01", 0));
    }

    @Test
    void featureIsAddedOnce() {
        Classroom lab = new Classroom("Lab_01", 30);
        lab.addFeature("Computers");
        lab.addFeature("Computers");
        assertEquals(1, lab.getFeatures().size());
    }
}
