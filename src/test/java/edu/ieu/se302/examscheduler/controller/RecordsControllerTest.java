package edu.ieu.se302.examscheduler.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import edu.ieu.se302.examscheduler.model.TimeSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecordsControllerTest {

    @Test
    void listsAreSplitAtCommasSpacesAndBrackets() {
        assertEquals(List.of("Std_ID_001", "Std_ID_002", "Std_ID_003"),
                RecordsController.splitList("['Std_ID_001', 'Std_ID_002'] Std_ID_003, Std_ID_001"));
        assertEquals(List.of(), RecordsController.splitList("  "));
    }

    @Test
    void namesAreChecked() {
        assertNull(RecordsController.checkName("CourseCode_21", "course code", false));
        assertEquals("The course code cannot be empty", RecordsController.checkName("", "course code", false));
        assertEquals("The course code cannot contain the character ;",
                RecordsController.checkName("A;B", "course code", false));
        assertEquals("The course code CourseCode_01 already exists",
                RecordsController.checkName("CourseCode_01", "course code", true));
    }

    @Test
    void timeSlotIsShownWithDayAndTimes() {
        TimeSlot slot = new TimeSlot(LocalDate.of(2027, 1, 11), 2, LocalTime.of(11, 30), LocalTime.of(13, 30));
        assertEquals("Mon 11.01.2027 · Slot 2 (11:30-13:30)", RecordsController.slotText(slot));
    }
}
