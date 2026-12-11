package edu.ieu.se302.examscheduler.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.ieu.se302.examscheduler.model.FileType;
import org.junit.jupiter.api.Test;

class DataControllerTest {

    @Test
    void errorTextUsesSingularForOneError() {
        assertEquals("1 error", DataController.errorText(1));
        assertEquals("3 errors", DataController.errorText(3));
    }

    @Test
    void rowZeroIsShownAsDash() {
        assertEquals("-", DataController.rowText(0));
        assertEquals("17", DataController.rowText(17));
    }

    @Test
    void everyFileTypeHasAName() {
        assertEquals("courses", DataController.typeName(FileType.COURSES));
        assertEquals("attendance lists", DataController.typeName(FileType.ATTENDANCE));
        assertEquals("invigilators", DataController.typeName(FileType.INVIGILATORS));
    }
}
