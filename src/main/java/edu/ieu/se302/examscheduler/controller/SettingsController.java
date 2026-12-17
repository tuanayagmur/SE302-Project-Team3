package edu.ieu.se302.examscheduler.controller;

import java.time.LocalDate;
import java.time.LocalTime;

import edu.ieu.se302.examscheduler.logic.ScheduleUpdater;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class SettingsController {

    @FXML private TextField changeoverField;
    @FXML private TextField durationField;
    @FXML private TextField studentsPerInvigilatorField;
    @FXML private TextField maxDutiesField;
    @FXML private TextField breakField;
    @FXML private Label messageLabel;

    private DataRepository repository;
    private MainController mainController;

    @FXML
    public void initialize() {
        repository = new DataRepository();

        ExamPeriod period = null;
        try {
            period = repository.loadExamPeriod();
        } catch (RuntimeException e) {
            showMessage("The saved settings could not be loaded.", "error-text");
        }

        if (period == null) {
            showValues(createDefaultPeriod());
            showMessage("No exam period is saved yet. Save the exam period first, then save the settings.", "hint-text");
        } else {
            showValues(period);
            showMessage("", "");
        }
    }

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private void onSave() {
        int changeover;
        int duration;
        int studentsPerInvigilator;
        int maxDuties;
        int breakMinutes;
        try {
            changeover = readNumber(changeoverField, "Changeover time");
            duration = readNumber(durationField, "Default exam duration");
            studentsPerInvigilator = readNumber(studentsPerInvigilatorField, "Students per invigilator");
            maxDuties = readNumber(maxDutiesField, "Maximum duties per day");
            breakMinutes = readNumber(breakField, "Break between duties");
        } catch (IllegalArgumentException e) {
            showMessage(e.getMessage(), "error-text");
            return;
        }

        try {
            // Load the period again, so the exam days and time slots are never overwritten with old data.
            ExamPeriod period = repository.loadExamPeriod();
            if (period == null) {
                showMessage("Save the exam period first (Exam Period screen).", "error-text");
                return;
            }
            period.setChangeoverTime(changeover);
            period.setDefaultExamDuration(duration);
            period.setStudentsPerInvigilator(studentsPerInvigilator);
            period.setMaxDutiesPerDay(maxDuties);
            period.setInvigilatorBreak(breakMinutes);
            repository.saveExamPeriod(period);
            new ScheduleUpdater(repository).onDataChanged(); // FR 26
        } catch (RuntimeException e) {
            Alert error = new Alert(Alert.AlertType.ERROR);
            error.setTitle("Save failed");
            error.setHeaderText("The settings could not be saved");
            error.setContentText(e.getMessage());
            error.showAndWait();
            return;
        }

        showMessage("Settings saved.", "ok-text");
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
    }

    /** Puts the default values in the fields. The user still has to click Save. */
    @FXML
    private void onReset() {
        showValues(createDefaultPeriod());
        showMessage("Default values restored. Click Save to keep them.", "hint-text");
    }

    private ExamPeriod createDefaultPeriod() {
        return new ExamPeriod(LocalDate.now(), LocalDate.now());
    }

    private void showValues(ExamPeriod period) {
        changeoverField.setText(String.valueOf(period.getChangeoverTime()));
        durationField.setText(String.valueOf(period.getDefaultExamDuration()));
        studentsPerInvigilatorField.setText(String.valueOf(period.getStudentsPerInvigilator()));
        maxDutiesField.setText(String.valueOf(period.getMaxDutiesPerDay()));
        breakField.setText(String.valueOf(period.getInvigilatorBreak()));
    }

    private int readNumber(TextField field, String name) {
        int value;
        try {
            value = Integer.parseInt(field.getText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be a whole number");
        }
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be greater than 0");
        }
        return value;
    }

    private void showMessage(String text, String styleClass) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().removeAll("ok-text", "error-text", "hint-text");
        if (!styleClass.isEmpty()) {
            messageLabel.getStyleClass().add(styleClass);
        }
    }
}
