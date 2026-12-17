package edu.ieu.se302.examscheduler.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import edu.ieu.se302.examscheduler.logic.ScheduleUpdater;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.TimeSlot;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class ExamPeriodController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @FXML private DatePicker startDatePicker;
    @FXML private DatePicker endDatePicker;
    @FXML private CheckBox excludeWeekendsBox;
    @FXML private DatePicker excludedDayPicker;
    @FXML private ListView<LocalDate> excludedDaysList;
    @FXML private VBox slotsBox;
    @FXML private Label summaryLabel;
    @FXML private Label messageLabel;

    private List<SlotRow> slotRows = new ArrayList<>();
    private DataRepository repository;
    private MainController mainController;
    private ExamPeriod savedPeriod;

    private static class SlotRow {
        HBox box;
        Label numberLabel;
        TextField startField;
        TextField endField;
    }

    @FXML
    public void initialize() {
        repository = new DataRepository();

        excludedDaysList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(LocalDate day, boolean empty) {
                super.updateItem(day, empty);
                setText(empty || day == null ? null : day.format(DAY_FORMAT));
            }
        });

        startDatePicker.valueProperty().addListener((obs, oldValue, newValue) -> updateSummary());
        endDatePicker.valueProperty().addListener((obs, oldValue, newValue) -> updateSummary());
        excludeWeekendsBox.selectedProperty().addListener((obs, oldValue, newValue) -> updateSummary());
        excludedDaysList.getItems().addListener((ListChangeListener<LocalDate>) change -> updateSummary());

        loadPeriod();
    }

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    private void loadPeriod() {
        try {
            savedPeriod = repository.loadExamPeriod();
        } catch (RuntimeException e) {
            savedPeriod = null;
            showMessage("The saved exam period could not be loaded: " + e.getMessage(), true);
        }

        if (savedPeriod == null) {
            excludeWeekendsBox.setSelected(true);
        } else {
            startDatePicker.setValue(savedPeriod.getStartDate());
            endDatePicker.setValue(savedPeriod.getEndDate());
            excludeWeekendsBox.setSelected(savedPeriod.isExcludeWeekends());
            excludedDaysList.getItems().setAll(savedPeriod.getDaysWithoutExams());
            for (LocalTime[] slot : getDailySlots(savedPeriod)) {
                addSlotRow(slot[0].toString(), slot[1].toString());
            }
        }

        if (slotRows.isEmpty()) {
            addSlotRow("09:00", "11:00");
            addSlotRow("11:30", "13:30");
            addSlotRow("14:00", "16:00");
            addSlotRow("16:30", "18:30");
        }
        updateSummary();
    }

    @FXML
    public void onAddSlot() {
        addSlotRow("", "");
    }

    private void onRemoveSlot(SlotRow row) {
        slotRows.remove(row);
        slotsBox.getChildren().remove(row.box);
        updateSlotNumbers();
        updateSummary();
    }

    @FXML
    private void onAddExcludedDay() {
        LocalDate day = excludedDayPicker.getValue();
        if (day == null) {
            showMessage("Choose a day first", true);
            return;
        }
        if (!excludedDaysList.getItems().contains(day)) {
            excludedDaysList.getItems().add(day);
            excludedDaysList.getItems().sort(null);
        }
        excludedDayPicker.setValue(null);
        showMessage("", false);
    }

    @FXML
    private void onRemoveExcludedDay() {
        LocalDate day = excludedDaysList.getSelectionModel().getSelectedItem();
        if (day == null) {
            showMessage("Select a day in the list first", true);
            return;
        }
        excludedDaysList.getItems().remove(day);
        showMessage("", false);
    }

    @FXML
    public void onSave() {
        LocalDate start = startDatePicker.getValue();
        LocalDate end = endDatePicker.getValue();
        if (start == null || end == null) {
            showMessage("Choose the start date and the end date", true);
            return;
        }
        if (end.isBefore(start)) {
            showMessage("The end date cannot be before the start date", true);
            return;
        }

        List<String> starts = new ArrayList<>();
        List<String> ends = new ArrayList<>();
        for (SlotRow row : slotRows) {
            starts.add(row.startField.getText());
            ends.add(row.endField.getText());
        }
        String slotError = checkSlots(starts, ends);
        if (slotError != null) {
            showMessage(slotError, true);
            return;
        }

        ExamPeriod period = new ExamPeriod(start, end);
        period.setExcludeWeekends(excludeWeekendsBox.isSelected());
        for (LocalDate day : excludedDaysList.getItems()) {
            period.addDayWithoutExams(day);
        }
        for (int i = 0; i < starts.size(); i++) {
            period.addDailySlot(parseTime(starts.get(i)), parseTime(ends.get(i)));
        }
        if (period.getTimeSlots().isEmpty()) {
            showMessage("There are no exam days between these dates", true);
            return;
        }

        if (savedPeriod != null) {
            period.setChangeoverTime(savedPeriod.getChangeoverTime());
            period.setDefaultExamDuration(savedPeriod.getDefaultExamDuration());
            period.setStudentsPerInvigilator(savedPeriod.getStudentsPerInvigilator());
            period.setMaxDutiesPerDay(savedPeriod.getMaxDutiesPerDay());
            period.setInvigilatorBreak(savedPeriod.getInvigilatorBreak());
        }

        try {
            repository.saveExamPeriod(period);
            new ScheduleUpdater(repository).onDataChanged(); // FR 26
        } catch (RuntimeException e) {
            showMessage("The exam period could not be saved: " + e.getMessage(), true);
            return;
        }

        savedPeriod = period;
        showMessage("The exam period was saved", false);
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
    }

    private void addSlotRow(String start, String end) {
        SlotRow row = new SlotRow();
        row.numberLabel = new Label();
        row.numberLabel.setPrefWidth(60);

        row.startField = new TextField(start);
        row.startField.setPromptText("09:00");
        row.startField.setPrefWidth(90);
        row.startField.textProperty().addListener((obs, oldValue, newValue) -> updateSummary());

        row.endField = new TextField(end);
        row.endField.setPromptText("11:00");
        row.endField.setPrefWidth(90);
        row.endField.textProperty().addListener((obs, oldValue, newValue) -> updateSummary());

        Button removeButton = new Button("×");
        removeButton.setOnAction(event -> onRemoveSlot(row));

        row.box = new HBox(10, row.numberLabel, row.startField, new Label("–"), row.endField, removeButton);
        row.box.setAlignment(Pos.CENTER_LEFT);

        slotRows.add(row);
        slotsBox.getChildren().add(row.box);
        updateSlotNumbers();
        updateSummary();
    }

    private void updateSlotNumbers() {
        for (int i = 0; i < slotRows.size(); i++) {
            slotRows.get(i).numberLabel.setText("Slot " + (i + 1));
        }
    }

    private void updateSummary() {
        LocalDate start = startDatePicker.getValue();
        LocalDate end = endDatePicker.getValue();
        if (start == null || end == null || end.isBefore(start)) {
            summaryLabel.setText("Choose the start and end dates");
            return;
        }
        int days = countExamDays(start, end, excludeWeekendsBox.isSelected(), excludedDaysList.getItems());
        summaryLabel.setText(summaryText(days, slotRows.size()));
    }

    private void showMessage(String text, boolean error) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().removeAll("ok-text", "error-text");
        messageLabel.getStyleClass().add(error ? "error-text" : "ok-text");
    }

    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text.trim(), TIME_FORMAT);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static String checkSlots(List<String> starts, List<String> ends) {
        if (starts.isEmpty()) {
            return "Add at least one time slot";
        }
        LocalTime previousEnd = null;
        for (int i = 0; i < starts.size(); i++) {
            int number = i + 1;
            LocalTime start = parseTime(starts.get(i));
            LocalTime end = parseTime(ends.get(i));
            if (start == null || end == null) {
                return "Slot " + number + ": write the times like 09:00";
            }
            if (!end.isAfter(start)) {
                return "Slot " + number + " must end after it starts";
            }
            if (previousEnd != null && start.isBefore(previousEnd)) {
                return "Slot " + number + " starts before slot " + (number - 1) + " ends";
            }
            previousEnd = end;
        }
        return null;
    }

    public static int countExamDays(LocalDate start, LocalDate end, boolean excludeWeekends, List<LocalDate> excludedDays) {
        ExamPeriod period = new ExamPeriod(start, end);
        period.setExcludeWeekends(excludeWeekends);
        for (LocalDate day : excludedDays) {
            period.addDayWithoutExams(day);
        }
        int count = 0;
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            if (period.isExamDay(day)) {
                count++;
            }
        }
        return count;
    }

    public static String summaryText(int days, int slots) {
        return days + " exam days × " + slots + " slots = " + (days * slots) + " time slots";
    }

    public static List<LocalTime[]> getDailySlots(ExamPeriod period) {
        List<LocalTime[]> slots = new ArrayList<>();
        LocalDate firstDay = null;
        for (TimeSlot slot : period.getTimeSlots()) {
            if (firstDay == null) {
                firstDay = slot.getDate();
            }
            if (!slot.getDate().equals(firstDay)) {
                break;
            }
            slots.add(new LocalTime[] {slot.getStartTime(), slot.getEndTime()});
        }
        return slots;
    }
}
