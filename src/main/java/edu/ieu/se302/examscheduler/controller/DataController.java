package edu.ieu.se302.examscheduler.controller;

import java.io.File;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import edu.ieu.se302.examscheduler.logic.ChangeSummary;
import edu.ieu.se302.examscheduler.logic.DataImporter;
import edu.ieu.se302.examscheduler.logic.ScheduleUpdater;
import edu.ieu.se302.examscheduler.logic.ImportError;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;

public class DataController {

    @FXML private Label coursesFile;
    @FXML private Label coursesStatus;
    @FXML private Label studentsFile;
    @FXML private Label studentsStatus;
    @FXML private Label attendanceFile;
    @FXML private Label attendanceStatus;
    @FXML private Label durationsFile;
    @FXML private Label durationsStatus;
    @FXML private Label classroomsFile;
    @FXML private Label classroomsStatus;
    @FXML private Label invigilatorsFile;
    @FXML private Label invigilatorsStatus;

    @FXML private Label errorsTitle;
    @FXML private TableView<ImportError> errorTable;
    @FXML private TableColumn<ImportError, String> fileColumn;
    @FXML private TableColumn<ImportError, String> rowColumn;
    @FXML private TableColumn<ImportError, String> reasonColumn;
    @FXML private Button continueButton;

    private Map<FileType, Label> fileLabels = new HashMap<>();
    private Map<FileType, Label> statusLabels = new HashMap<>();

    private DataRepository repository;
    private DataImporter importer;
    private MainController mainController;
    private FileType waitingType;

    @FXML
    public void initialize() {
        fileLabels.put(FileType.COURSES, coursesFile);
        fileLabels.put(FileType.STUDENTS, studentsFile);
        fileLabels.put(FileType.ATTENDANCE, attendanceFile);
        fileLabels.put(FileType.DURATIONS, durationsFile);
        fileLabels.put(FileType.CLASSROOMS, classroomsFile);
        fileLabels.put(FileType.INVIGILATORS, invigilatorsFile);

        statusLabels.put(FileType.COURSES, coursesStatus);
        statusLabels.put(FileType.STUDENTS, studentsStatus);
        statusLabels.put(FileType.ATTENDANCE, attendanceStatus);
        statusLabels.put(FileType.DURATIONS, durationsStatus);
        statusLabels.put(FileType.CLASSROOMS, classroomsStatus);
        statusLabels.put(FileType.INVIGILATORS, invigilatorsStatus);

        fileColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().file()));
        rowColumn.setCellValueFactory(c -> new SimpleStringProperty(rowText(c.getValue().row())));
        reasonColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().reason()));

        repository = new DataRepository();
        importer = new DataImporter(repository);

        showErrors(null, List.of());
        continueButton.setDisable(true);
        showSavedData();
    }

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private void onImportCourses() {
        onImport(FileType.COURSES);
    }

    @FXML
    private void onImportStudents() {
        onImport(FileType.STUDENTS);
    }

    @FXML
    private void onImportAttendance() {
        onImport(FileType.ATTENDANCE);
    }

    @FXML
    private void onImportDurations() {
        onImport(FileType.DURATIONS);
    }

    @FXML
    private void onImportClassrooms() {
        onImport(FileType.CLASSROOMS);
    }

    @FXML
    private void onImportInvigilators() {
        onImport(FileType.INVIGILATORS);
    }

    public void onImport(FileType type) {
        // A checked file that is not saved yet would be lost, and the next files may need its data
        // (for example the attendance lists need the saved courses and students), so ask first.
        if (waitingType != null && waitingType != type && !askSaveWaiting()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose the " + typeName(type) + " file");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text files", "*.txt", "*.csv"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("All files", "*.*"));
        File file = chooser.showOpenDialog(errorTable.getScene().getWindow());
        if (file == null) {
            return;
        }

        if (waitingType != null && waitingType != type) {
            setStatus(waitingType, "Checked, not saved", "");
        }
        waitingType = null;
        continueButton.setDisable(true);

        fileLabels.get(type).setText(file.getName());
        List<ImportError> errors = importer.importFile(file, type);

        if (errors.isEmpty()) {
            ChangeSummary summary = importer.getChangeSummary();
            setStatus(type, "OK · " + summary, "ok-text");
            waitingType = type;
            continueButton.setDisable(false);
            showErrors(null, List.of());
        } else {
            setStatus(type, errorText(errors.size()), "error-text");
            showErrors(file.getName(), errors);
        }
    }

    /**
     * Asks whether the checked file should be saved before another file is imported.
     * Returns false if the user cancels the new import.
     */
    private boolean askSaveWaiting() {
        ChangeSummary summary = importer.getChangeSummary();
        ButtonType save = new ButtonType("Save it", ButtonBar.ButtonData.YES);
        ButtonType skip = new ButtonType("Don't save", ButtonBar.ButtonData.NO);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", save, skip, ButtonType.CANCEL);
        alert.setTitle("Save the data");
        alert.setHeaderText("The " + typeName(waitingType) + " file is checked but not saved yet. Save it now?");
        alert.setContentText(summaryText(summary)
                + "\nFiles that come later, such as the attendance lists, need the saved data.");
        Optional<ButtonType> answer = alert.showAndWait();
        if (answer.isEmpty() || answer.get() == ButtonType.CANCEL) {
            return false;
        }
        if (answer.get() == save) {
            return saveWaiting(summary);
        }
        return true;
    }

    private static String summaryText(ChangeSummary summary) {
        return summary.added() + " records will be added, "
                + summary.changed() + " changed and "
                + summary.removed() + " removed.";
    }

    @FXML
    public void onContinue() {
        if (waitingType == null) {
            return;
        }
        ChangeSummary summary = importer.getChangeSummary();
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Save the data");
        alert.setHeaderText("Save the " + typeName(waitingType) + " file?");
        alert.setContentText(summaryText(summary));
        Optional<ButtonType> answer = alert.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        saveWaiting(summary);
    }

    /** Saves the checked file (FR 25) and marks the schedule as outdated (FR 26); false if the save failed. */
    private boolean saveWaiting(ChangeSummary summary) {
        try {
            importer.confirmSave();
            new ScheduleUpdater(repository).onDataChanged(); // FR 26
        } catch (RuntimeException e) {
            Alert error = new Alert(Alert.AlertType.ERROR);
            error.setTitle("Save failed");
            error.setHeaderText("The data could not be saved");
            error.setContentText(e.getMessage());
            error.showAndWait();
            return false;
        }

        setStatus(waitingType, "Saved · " + summary, "ok-text");
        waitingType = null;
        continueButton.setDisable(true);
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        return true;
    }

    public void showErrors(String fileName, List<ImportError> errors) {
        errorTable.getItems().setAll(errors);
        boolean hasErrors = !errors.isEmpty();
        errorsTitle.setText(hasErrors ? "Errors (" + fileName + ")" : "Errors");
        errorsTitle.setVisible(hasErrors);
        errorsTitle.setManaged(hasErrors);
        errorTable.setVisible(hasErrors);
        errorTable.setManaged(hasErrors);
    }

    private void showSavedData() {
        for (FileType type : FileType.values()) {
            String text = savedText(type);
            if (text.equals("Not loaded") || text.equals("-")) {
                setStatus(type, text, "");
            } else {
                setStatus(type, text, "ok-text");
            }
        }
    }

    private String savedText(FileType type) {
        if (type == FileType.DURATIONS) {
            return "-";
        }
        List<Object> data;
        try {
            data = repository.loadCurrentData(type);
        } catch (RuntimeException e) {
            return "Not loaded";
        }

        int count = data.size();
        if (type == FileType.ATTENDANCE) {
            count = 0;
            for (Object o : data) {
                if (!((Course) o).getStudents().isEmpty()) {
                    count++;
                }
            }
        }
        if (count == 0) {
            return "Not loaded";
        }
        return count + " saved";
    }

    private void setStatus(FileType type, String text, String styleClass) {
        Label label = statusLabels.get(type);
        label.setText(text);
        label.getStyleClass().removeAll("ok-text", "error-text");
        if (!styleClass.isEmpty()) {
            label.getStyleClass().add(styleClass);
        }
    }

    public static String errorText(int count) {
        if (count == 1) {
            return "1 error";
        }
        return count + " errors";
    }

    public static String rowText(int row) {
        if (row <= 0) {
            return "-";
        }
        return String.valueOf(row);
    }

    public static String typeName(FileType type) {
        switch (type) {
            case COURSES:
                return "courses";
            case STUDENTS:
                return "students";
            case ATTENDANCE:
                return "attendance lists";
            case DURATIONS:
                return "exam durations";
            case CLASSROOMS:
                return "classrooms";
            default:
                return "invigilators";
        }
    }
}
