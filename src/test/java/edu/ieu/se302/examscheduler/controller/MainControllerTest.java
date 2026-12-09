package edu.ieu.se302.examscheduler.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MainControllerTest {

    @Test
    void allScreenFilesExist() {
        String[] screens = {"Data", "Exam Period", "Schedule", "Settings"};
        for (String screen : screens) {
            assertNotNull(MainController.class.getResource(MainController.getFxmlFile(screen)));
        }
    }

    @Test
    void unknownScreenGivesError() {
        assertThrows(IllegalArgumentException.class, () -> MainController.getFxmlFile("Help"));
    }
}
