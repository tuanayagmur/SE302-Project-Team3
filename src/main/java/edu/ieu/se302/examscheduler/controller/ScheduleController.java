package edu.ieu.se302.examscheduler.controller;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import edu.ieu.se302.examscheduler.logic.InvigilatorAssigner;
import edu.ieu.se302.examscheduler.logic.PdfExporter;
import edu.ieu.se302.examscheduler.logic.ScheduleExporter;
import edu.ieu.se302.examscheduler.logic.ScheduleGenerator;
import edu.ieu.se302.examscheduler.logic.ScheduleUpdater;
import edu.ieu.se302.examscheduler.logic.ScheduleValidator;
import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduleStatus;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

public class ScheduleController {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("EEE dd.MM.yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML private VBox root;
    @FXML private Button generateButton;
    @FXML private Button cancelButton;
    @FXML private ProgressIndicator progress;
    @FXML private Button exportButton;
    @FXML private Button pdfButton;
    @FXML private Button printButton;
    @FXML private Label statusLabel;
    @FXML private Label outdatedLabel;
    @FXML private GridPane calendarGrid;
    @FXML private ScrollPane calendarScroll;
    @FXML private ChoiceBox<String> viewChoice;
    @FXML private TextField searchField;
    @FXML private TableView<String[]> listTable;
    @FXML private Label messageLabel;
    @FXML private Label problemsTitle;
    @FXML private ListView<String> problemsList;

    private DataRepository repository;
    private MainController mainController;
    private ExamPeriod period;
    private ExamSchedule schedule;
    private ScheduleValidator validator;
    private List<String> violations = new ArrayList<>();
    private Task<ExamSchedule> task;
    private ScheduledExam draggedExam;

    @FXML
    public void initialize() {
        repository = new DataRepository();
        problemsTitle.managedProperty().bind(problemsTitle.visibleProperty());
        problemsList.managedProperty().bind(problemsList.visibleProperty());
        progress.managedProperty().bind(progress.visibleProperty());
        cancelButton.managedProperty().bind(cancelButton.visibleProperty());
        setRunning(false);
        showProblems(null, List.of());

        // FR 17: the schedule by day (calendar), classroom, course or student; FR 18: search
        viewChoice.getItems().setAll(VIEWS);
        viewChoice.setValue(VIEWS.get(0));
        calendarScroll.managedProperty().bind(calendarScroll.visibleProperty());
        listTable.managedProperty().bind(listTable.visibleProperty());
        viewChoice.valueProperty().addListener((obs, old, value) -> showCalendar());
        searchField.textProperty().addListener((obs, old, value) -> showCalendar());

        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                refresh();
            }
        });
    }

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    public void refresh() {
        if (isRunning()) {
            return;
        }
        try {
            period = repository.loadExamPeriod();
            schedule = repository.loadExamSchedule();
        } catch (RuntimeException e) {
            period = null;
            schedule = null;
            messageLabel.setText("The saved data could not be loaded: " + e.getMessage());
            messageLabel.getStyleClass().setAll("label", "error-text");
        }
        validator = null;
        violations = new ArrayList<>();
        if (schedule != null && period != null) {
            validator = new ScheduleValidator(period);
            violations = validator.validate(schedule);
        }
        showCalendar();
        updateStatusBar(schedule);
    }

    @FXML
    public void onGenerate() {
        if (isRunning()) {
            return;
        }
        List<Course> courses;
        List<Classroom> classrooms;
        try {
            period = repository.loadExamPeriod();
            courses = castList(repository.loadCurrentData(FileType.COURSES), Course.class);
            classrooms = castList(repository.loadCurrentData(FileType.CLASSROOMS), Classroom.class);
        } catch (RuntimeException e) {
            showMessage("The data could not be loaded: " + e.getMessage(), true);
            return;
        }

        String missing = missingData(period, courses.size(), classrooms.size());
        if (missing != null) {
            showMessage(missing, true);
            showProblems(null, List.of());
            return;
        }

        // FR 42: an outdated schedule can be updated, so that most exams keep their old time slots
        if (schedule != null && schedule.getStatus() == ScheduleStatus.OUTDATED && askUpdate()) {
            updateSchedule();
            return;
        }

        ScheduleGenerator generator = new ScheduleGenerator(courses, classrooms, period);
        List<String> feasibility = generator.checkFeasibility();
        if (!feasibility.isEmpty()) {
            showMessage("A schedule is not possible. Change the exam period or the settings and try again.", true);
            showProblems("Why the schedule is not possible", feasibility);
            return;
        }

        ExamPeriod usedPeriod = period;
        task = new Task<>() {
            @Override
            protected ExamSchedule call() {
                return generator.generate();
            }
        };
        task.setOnSucceeded(e -> {
            setRunning(false);
            finishGenerate(task.getValue(), generator.getProblems(), usedPeriod);
        });
        task.setOnCancelled(e -> {
            setRunning(false);
            showMessage("Cancelled. The old schedule was not changed.", false);
        });
        task.setOnFailed(e -> {
            setRunning(false);
            showMessage("The schedule could not be created: " + task.getException().getMessage(), true);
        });

        setRunning(true);
        showMessage("Creating the schedule...", false);
        showProblems(null, List.of());
        Thread thread = new Thread(task, "schedule-generator");
        thread.setDaemon(true);
        thread.start();
    }

    private void finishGenerate(ExamSchedule newSchedule, List<String> problems, ExamPeriod usedPeriod) {
        ScheduleValidator newValidator = new ScheduleValidator(usedPeriod);
        List<String> newViolations = newValidator.validate(newSchedule);
        List<String> warnings = assignInvigilators(newSchedule);
        try {
            repository.saveSchedule(newSchedule);
        } catch (RuntimeException e) {
            showMessage("The schedule could not be saved: " + e.getMessage(), true);
            return;
        }

        schedule = newSchedule;
        period = usedPeriod;
        validator = newValidator;
        violations = newViolations;
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        showCalendar();
        updateStatusBar(schedule);

        List<String> all = new ArrayList<>(problems);
        all.addAll(violations);
        all.addAll(warnings);
        if (problems.isEmpty()) {
            showMessage("The schedule was created and saved", false);
        } else {
            showMessage(problems.size() + " of " + (problems.size() + schedule.getExams().size())
                    + " courses could not be scheduled", true);
        }
        showProblems(all.isEmpty() ? null : "Problems and warnings", all);
    }

    private boolean askUpdate() {
        ButtonType update = new ButtonType("Update the schedule", ButtonBar.ButtonData.YES);
        ButtonType create = new ButtonType("Create a new schedule", ButtonBar.ButtonData.NO);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", update, create);
        alert.setTitle("The schedule is outdated");
        alert.setHeaderText("The data changed after the schedule was created.");
        alert.setContentText("Update the schedule to move only the exams that are affected by the change, "
                + "or create a new schedule from the beginning.");
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == update;
    }

    private void updateSchedule() {
        List<String> problems;
        try {
            problems = new ScheduleUpdater(repository).update(schedule);
        } catch (RuntimeException e) {
            showMessage("The schedule could not be updated: " + e.getMessage(), true);
            return;
        }
        if (!problems.isEmpty()) {
            showMessage("The schedule could not be updated. Create a new schedule instead.", true);
            showProblems("Why the schedule could not be updated", problems);
            refresh();
            return;
        }
        List<String> warnings = assignInvigilators(schedule);
        try {
            repository.saveSchedule(schedule);
        } catch (RuntimeException e) {
            showMessage("The schedule could not be saved: " + e.getMessage(), true);
            return;
        }
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        refresh();
        showMessage("The schedule was updated; only the affected exams were moved", false);
        showProblems(warnings.isEmpty() ? null : "Invigilator warnings", warnings);
    }

    @FXML
    public void onCancel() {
        if (isRunning()) {
            task.cancel();
        }
    }

    public boolean onMoveExam(ScheduledExam exam, TimeSlot slot) {
        if (exam == null || slot == null || schedule == null || period == null || isRunning()) {
            return false;
        }
        if (slot.equals(exam.getTimeSlot())) {
            return false;
        }
        if (validator == null) {
            validator = new ScheduleValidator(period);
            validator.validate(schedule);
        }

        String code = exam.getCourse().getCode();
        List<String> errors = validator.checkMove(exam, slot);
        if (!errors.isEmpty()) {
            showMessage(code + " was not moved to " + slotText(slot) + ", because it breaks a rule", true);
            showProblems("Broken rules", errors);
            return false;
        }

        TimeSlot oldSlot = exam.getTimeSlot();
        exam.setTimeSlot(slot);
        List<String> warnings = assignInvigilators(schedule);
        try {
            repository.saveSchedule(schedule);
        } catch (RuntimeException e) {
            exam.setTimeSlot(oldSlot);
            showMessage("The move could not be saved: " + e.getMessage(), true);
            return false;
        }

        violations = validator.validate(schedule);
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        showCalendar();
        updateStatusBar(schedule);
        showMessage(code + " was moved to " + slotText(slot), false);
        showProblems(warnings.isEmpty() ? null : "Invigilator warnings", warnings);
        return true;
    }

    @FXML
    public void onExportCsv() {
        if (schedule == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export the schedule");
        chooser.setInitialFileName("exam-schedule.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = chooser.showSaveDialog(root.getScene().getWindow());
        if (file == null) {
            return;
        }
        try {
            List<File> files = new ScheduleExporter().exportToCsv(schedule, file);
            List<String> names = new ArrayList<>();
            files.forEach(f -> names.add(f.getName()));
            showMessage("The schedule was exported to " + String.join(", ", names), false);
        } catch (RuntimeException e) {
            showMessage("The file could not be written: " + e.getMessage(), true);
        }
    }

    @FXML
    public void onPrint() {
        if (schedule == null) {
            return;
        }
        try {
            if (new ScheduleExporter().print(schedule)) {
                showMessage("The schedule was sent to the printer", false);
            } else {
                showMessage("Printing was cancelled", false);
            }
        } catch (RuntimeException e) {
            showMessage("The schedule could not be printed: " + e.getMessage(), true);
        }
    }

    @FXML
    public void onSavePdf() {
        if (schedule == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save the schedule as PDF");
        chooser.setInitialFileName("exam-schedule.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files", "*.pdf"));
        File file = chooser.showSaveDialog(root.getScene().getWindow());
        if (file == null) {
            return;
        }
        try {
            new PdfExporter().exportToPdf(schedule, file);
            showMessage("The schedule was saved as " + file.getName(), false);
        } catch (RuntimeException e) {
            showMessage("The PDF file could not be written: " + e.getMessage(), true);
        }
    }

    public void updateStatusBar(ExamSchedule s) {
        if (s == null) {
            statusLabel.setText("No schedule yet. Click Generate to create it.");
            outdatedLabel.setVisible(false);
        } else {
            statusLabel.setText(statusText(s.getExams().size(), violations.size(), hasInvigilators(s)));
            outdatedLabel.setVisible(s.getStatus() == ScheduleStatus.OUTDATED);
        }
        boolean noSchedule = s == null || isRunning();
        exportButton.setDisable(noSchedule);
        pdfButton.setDisable(noSchedule);
        printButton.setDisable(noSchedule);
    }

    private void showCalendar() {
        String view = viewChoice.getValue() == null ? VIEWS.get(0) : viewChoice.getValue();
        boolean calendar = view.equals(VIEWS.get(0));
        calendarScroll.setVisible(calendar);
        listTable.setVisible(!calendar);
        if (!calendar) {
            showList(view);
            return;
        }
        calendarGrid.getChildren().clear();
        if (period == null) {
            Label hint = new Label("Save the exam period first.");
            hint.getStyleClass().add("hint-text");
            calendarGrid.add(hint, 0, 0);
            return;
        }

        List<TimeSlot> slots = period.getTimeSlots();
        List<LocalDate> days = examDays(slots);
        int slotCount = slotCount(slots);
        Map<String, TimeSlot> slotMap = new HashMap<>();
        for (TimeSlot slot : slots) {
            slotMap.put(key(slot.getDate(), slot.getSlotNumber()), slot);
        }

        calendarGrid.add(headCell(""), 0, 0);
        for (int d = 0; d < days.size(); d++) {
            calendarGrid.add(headCell(days.get(d).format(DAY_FORMAT)), d + 1, 0);
        }
        for (int n = 1; n <= slotCount; n++) {
            String text = "Slot " + n;
            if (!days.isEmpty()) {
                TimeSlot first = slotMap.get(key(days.get(0), n));
                if (first != null) {
                    text += "\n" + first.getStartTime().format(TIME_FORMAT) + "-" + first.getEndTime().format(TIME_FORMAT);
                }
            }
            calendarGrid.add(headCell(text), 0, n);
        }

        for (int d = 0; d < days.size(); d++) {
            for (int n = 1; n <= slotCount; n++) {
                TimeSlot slot = slotMap.get(key(days.get(d), n));
                if (slot != null) {
                    calendarGrid.add(slotCell(slot), d + 1, n);
                }
            }
        }
    }

    private Label headCell(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("calendar-head");
        label.setMaxWidth(Double.MAX_VALUE);
        label.setMaxHeight(Double.MAX_VALUE);
        return label;
    }

    private VBox slotCell(TimeSlot slot) {
        VBox cell = new VBox(4);
        cell.getStyleClass().add("calendar-cell");
        if (schedule != null) {
            for (ScheduledExam exam : schedule.getExams()) {
                if (slot.equals(exam.getTimeSlot())) {
                    cell.getChildren().add(examBox(exam));
                }
            }
        }

        cell.setOnDragOver(e -> {
            if (draggedExam != null && !slot.equals(draggedExam.getTimeSlot())) {
                e.acceptTransferModes(TransferMode.MOVE);
            }
            e.consume();
        });
        cell.setOnDragEntered(e -> {
            if (draggedExam != null && !slot.equals(draggedExam.getTimeSlot())) {
                cell.getStyleClass().add("drop-target");
            }
        });
        cell.setOnDragExited(e -> cell.getStyleClass().remove("drop-target"));
        cell.setOnDragDropped(e -> {
            ScheduledExam exam = draggedExam;
            draggedExam = null;
            e.setDropCompleted(onMoveExam(exam, slot));
            e.consume();
        });
        return cell;
    }

    private Label examBox(ScheduledExam exam) {
        Label box = new Label(examText(exam));
        box.getStyleClass().add("exam-box");
        String search = searchText();
        if (!search.isEmpty()) {
            box.getStyleClass().add(matches(exam, search) ? "exam-match" : "exam-dim");
        }
        box.setMaxWidth(Double.MAX_VALUE);

        box.setOnMouseClicked(e -> {
            if (e.isStillSincePress()) {
                showExamDetails(exam);
            }
        });
        box.setOnDragDetected(e -> {
            if (isRunning()) {
                return;
            }
            draggedExam = exam;
            Dragboard board = box.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString(exam.getCourse().getCode());
            board.setContent(content);
            e.consume();
        });
        box.setOnDragDone(e -> draggedExam = null);
        return box;
    }

    private void showExamDetails(ScheduledExam exam) {
        TextArea text = new TextArea(detailsText(exam));
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefSize(460, 300);

        ButtonType changeRooms = new ButtonType("Change classrooms", ButtonBar.ButtonData.LEFT);
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "", changeRooms, ButtonType.CLOSE);
        alert.setTitle("Exam details");
        alert.setHeaderText(exam.getCourse().getCode() + " · " + slotText(exam.getTimeSlot()));
        alert.getDialogPane().setContent(text);
        Optional<ButtonType> answer = alert.showAndWait();
        if (answer.isPresent() && answer.get() == changeRooms && !isRunning()) {
            chooseClassrooms(exam);
        }
    }

    /** FR 19: moves an exam to other classrooms by hand; the move is rejected if it breaks a rule (FR 40). */
    private void chooseClassrooms(ScheduledExam exam) {
        Map<String, Classroom> rooms = classroomsByName();
        ListView<Classroom> list = new ListView<>(FXCollections.observableArrayList(rooms.values()));
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setPrefSize(360, 260);
        list.setCellFactory(v -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Classroom room, boolean empty) {
                super.updateItem(room, empty);
                setText(empty || room == null ? null : room.getName() + " (" + room.getCapacity() + " seats"
                        + (room.getFeatures().isEmpty() ? "" : ", " + String.join(", ", room.getFeatures())) + ")");
            }
        });
        for (ClassroomAllocation allocation : exam.getAllocations()) {
            list.getSelectionModel().select(allocation.getClassroom());
        }
        Label hint = new Label(exam.getStudents().size() + " students. Hold Ctrl (Cmd on a Mac) to choose more than one classroom.");
        hint.getStyleClass().add("hint-text");
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION);
        dialog.setTitle("Change classrooms");
        dialog.setHeaderText("Classrooms for " + exam.getCourse().getCode());
        dialog.getDialogPane().setContent(new VBox(8, list, hint));
        Optional<ButtonType> answer = dialog.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        onChangeClassrooms(exam, new ArrayList<>(list.getSelectionModel().getSelectedItems()));
    }

    public boolean onChangeClassrooms(ScheduledExam exam, List<Classroom> chosen) {
        if (schedule == null || period == null || isRunning()) {
            return false;
        }
        String code = exam.getCourse().getCode();
        List<ClassroomAllocation> newAllocations = seatStudents(exam, chosen);
        if (newAllocations == null) {
            showMessage(code + " was not moved: the chosen classrooms have fewer seats than its "
                    + exam.getStudents().size() + " students", true);
            return false;
        }
        if (validator == null) {
            validator = new ScheduleValidator(period);
            validator.validate(schedule);
        }
        List<ClassroomAllocation> oldAllocations = new ArrayList<>(exam.getAllocations());
        exam.getAllocations().clear();
        exam.getAllocations().addAll(newAllocations);
        List<String> errors = validator.checkMove(exam, exam.getTimeSlot());
        if (!errors.isEmpty()) {
            exam.getAllocations().clear();
            exam.getAllocations().addAll(oldAllocations);
            showMessage(code + " was not moved to the chosen classrooms, because it breaks a rule", true);
            showProblems("Broken rules", errors);
            return false;
        }
        List<String> warnings = assignInvigilators(schedule);
        try {
            repository.saveSchedule(schedule);
        } catch (RuntimeException e) {
            exam.getAllocations().clear();
            exam.getAllocations().addAll(oldAllocations);
            showMessage("The change could not be saved: " + e.getMessage(), true);
            return false;
        }
        violations = validator.validate(schedule);
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        showCalendar();
        updateStatusBar(schedule);
        List<String> names = new ArrayList<>();
        chosen.forEach(room -> names.add(room.getName()));
        showMessage(code + " was moved to " + String.join(", ", names), false);
        showProblems(warnings.isEmpty() ? null : "Invigilator warnings", warnings);
        return true;
    }

    /**
     * Every classroom by name. The classrooms of the schedule come first, so that the same classroom is the same
     * object in every exam, which the validator needs to find two exams in one classroom.
     */
    private Map<String, Classroom> classroomsByName() {
        Map<String, Classroom> rooms = new LinkedHashMap<>();
        for (ScheduledExam e : schedule.getExams()) {
            for (ClassroomAllocation allocation : e.getAllocations()) {
                rooms.putIfAbsent(allocation.getClassroom().getName(), allocation.getClassroom());
            }
        }
        try {
            for (Object o : repository.loadCurrentData(FileType.CLASSROOMS)) {
                rooms.putIfAbsent(((Classroom) o).getName(), (Classroom) o);
            }
        } catch (RuntimeException e) {
            showMessage("The classrooms could not be loaded: " + e.getMessage(), true);
        }
        List<Classroom> sorted = new ArrayList<>(rooms.values());
        sorted.sort(Comparator.comparing(Classroom::getName));
        Map<String, Classroom> result = new LinkedHashMap<>();
        sorted.forEach(room -> result.put(room.getName(), room));
        return result;
    }

    /** Seats the students of the exam in the chosen classrooms in order; null if there are too few seats. */
    static List<ClassroomAllocation> seatStudents(ScheduledExam exam, List<Classroom> chosen) {
        int seats = 0;
        for (Classroom room : chosen) {
            seats += room.getCapacity();
        }
        if (chosen.isEmpty() || seats < exam.getStudents().size()) {
            return null;
        }
        List<ClassroomAllocation> result = new ArrayList<>();
        int next = 0;
        List<Student> students = exam.getStudents();
        for (Classroom room : chosen) {
            ClassroomAllocation allocation = new ClassroomAllocation(room);
            while (next < students.size() && !allocation.isFull()) {
                allocation.addStudent(students.get(next++));
            }
            if (allocation.getStudentCount() > 0) {
                result.add(allocation);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ FR 17, 18: list views and search

    static final List<String> VIEWS = List.of("By day (calendar)", "By classroom", "By course", "By student");

    private String searchText() {
        return searchField == null || searchField.getText() == null ? ""
                : searchField.getText().trim().toLowerCase(Locale.ROOT);
    }

    private void showList(String view) {
        listTable.getColumns().clear();
        String[] headers = listHeaders(view);
        for (int i = 0; i < headers.length; i++) {
            final int index = i;
            TableColumn<String[], String> column = new TableColumn<>(headers[i]);
            column.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue()[index]));
            column.setPrefWidth(headers[i].equals("Students") || headers[i].equals("Invigilators") ? 220 : 110);
            listTable.getColumns().add(column);
        }
        List<String[]> rows = schedule == null ? List.of() : listRows(schedule, view);
        String search = searchText();
        FilteredList<String[]> filtered = new FilteredList<>(FXCollections.observableArrayList(rows));
        filtered.setPredicate(row -> rowMatches(row, search));
        SortedList<String[]> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(listTable.comparatorProperty());
        listTable.setItems(sorted);
        listTable.setPlaceholder(new Label(schedule == null ? "There is no schedule yet" : "No exam matches the search"));
    }

    static boolean matches(ScheduledExam exam, String search) {
        if (exam.getCourse().getCode().toLowerCase(Locale.ROOT).contains(search)) {
            return true;
        }
        for (ClassroomAllocation allocation : exam.getAllocations()) {
            if (allocation.getClassroom().getName().toLowerCase(Locale.ROOT).contains(search)) {
                return true;
            }
            for (Invigilator invigilator : allocation.getInvigilators()) {
                if (invigilator.getName().toLowerCase(Locale.ROOT).contains(search)) {
                    return true;
                }
            }
        }
        for (Student student : exam.getStudents()) {
            if (student.getId().toLowerCase(Locale.ROOT).equals(search)) {
                return true;
            }
        }
        return false;
    }

    static boolean rowMatches(String[] row, String search) {
        if (search.isEmpty()) {
            return true;
        }
        for (String cell : row) {
            if (cell.toLowerCase(Locale.ROOT).contains(search)) {
                return true;
            }
        }
        return false;
    }

    static String[] listHeaders(String view) {
        if (view.equals(VIEWS.get(1))) {
            return new String[] {"Classroom", "Date", "Slot", "Time", "Course", "Students", "Invigilators"};
        } else if (view.equals(VIEWS.get(3))) {
            return new String[] {"Student", "Date", "Slot", "Time", "Course", "Classroom"};
        }
        return new String[] {"Course", "Date", "Slot", "Time", "Classrooms", "Students", "Invigilators"};
    }

    /** The rows of a list view, sorted by classroom, course or student and then by time. */
    static List<String[]> listRows(ExamSchedule s, String view) {
        List<ScheduledExam> exams = new ArrayList<>(s.getExams());
        exams.removeIf(e -> e.getTimeSlot() == null);
        exams.sort(Comparator.comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparing(e -> e.getTimeSlot().getSlotNumber()));
        List<String[]> rows = new ArrayList<>();
        for (ScheduledExam exam : exams) {
            String date = exam.getTimeSlot().getDate().format(DATE_FORMAT);
            String slot = String.valueOf(exam.getTimeSlot().getSlotNumber());
            String time = exam.getStartTime().format(TIME_FORMAT) + "-" + exam.getEndTime().format(TIME_FORMAT);
            String code = exam.getCourse().getCode();
            if (view.equals(VIEWS.get(1))) {
                for (ClassroomAllocation a : exam.getAllocations()) {
                    rows.add(new String[] {a.getClassroom().getName(), date, slot, time, code,
                        String.valueOf(a.getStudentCount()), invigilatorNames(a.getInvigilators())});
                }
            } else if (view.equals(VIEWS.get(3))) {
                for (ClassroomAllocation a : exam.getAllocations()) {
                    for (Student student : a.getStudents()) {
                        rows.add(new String[] {student.getId(), date, slot, time, code, a.getClassroom().getName()});
                    }
                }
            } else {
                List<String> rooms = new ArrayList<>();
                List<Invigilator> people = new ArrayList<>();
                for (ClassroomAllocation a : exam.getAllocations()) {
                    rooms.add(a.getClassroom().getName());
                    people.addAll(a.getInvigilators());
                }
                rows.add(new String[] {code, date, slot, time, String.join(", ", rooms),
                    String.valueOf(exam.getStudents().size()), invigilatorNames(people)});
            }
        }
        // a stable sort keeps the time order inside each classroom, course or student
        rows.sort(Comparator.comparing((String[] row) -> row[0]));
        return rows;
    }

    private static String invigilatorNames(List<Invigilator> list) {
        List<String> names = new ArrayList<>();
        list.forEach(i -> names.add(i.getName()));
        return names.isEmpty() ? "-" : String.join(", ", names);
    }

    private List<String> assignInvigilators(ExamSchedule s) {
        try {
            return new InvigilatorAssigner(repository).assign(s);
        } catch (RuntimeException e) {
            return List.of("Invigilators could not be assigned: " + e.getMessage());
        }
    }

    private void setRunning(boolean running) {
        generateButton.setDisable(running);
        cancelButton.setVisible(running);
        progress.setVisible(running);
        boolean noSchedule = running || schedule == null;
        exportButton.setDisable(noSchedule);
        pdfButton.setDisable(noSchedule);
        printButton.setDisable(noSchedule);
    }

    private boolean isRunning() {
        return task != null && task.isRunning();
    }

    private void showMessage(String text, boolean error) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().setAll("label", error ? "error-text" : "ok-text");
    }

    private void showProblems(String title, List<String> problems) {
        boolean show = title != null && !problems.isEmpty();
        problemsTitle.setText(show ? title + " (" + problems.size() + ")" : "");
        problemsTitle.setVisible(show);
        problemsList.getItems().setAll(problems);
        problemsList.setVisible(show);
    }

    private static String key(LocalDate day, int slotNumber) {
        return day + "#" + slotNumber;
    }

    static <T> List<T> castList(List<Object> list, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Object o : list) {
            result.add(type.cast(o));
        }
        return result;
    }

    static String missingData(ExamPeriod period, int courses, int classrooms) {
        if (period == null) {
            return "Save the exam period first";
        }
        if (courses == 0) {
            return "Import the courses first";
        }
        if (classrooms == 0) {
            return "Import the classrooms first";
        }
        return null;
    }

    static List<LocalDate> examDays(List<TimeSlot> slots) {
        TreeSet<LocalDate> days = new TreeSet<>();
        for (TimeSlot slot : slots) {
            days.add(slot.getDate());
        }
        return new ArrayList<>(days);
    }

    static int slotCount(List<TimeSlot> slots) {
        int max = 0;
        for (TimeSlot slot : slots) {
            max = Math.max(max, slot.getSlotNumber());
        }
        return max;
    }

    static String slotText(TimeSlot slot) {
        return slot.getDate().format(DATE_FORMAT) + " slot " + slot.getSlotNumber() + " ("
                + slot.getStartTime().format(TIME_FORMAT) + "-" + slot.getEndTime().format(TIME_FORMAT) + ")";
    }

    static String examText(ScheduledExam exam) {
        List<ClassroomAllocation> rooms = exam.getAllocations();
        if (rooms.isEmpty()) {
            return exam.getCourse().getCode();
        }
        if (rooms.size() == 1) {
            return exam.getCourse().getCode() + "\n" + rooms.get(0).getClassroom().getName();
        }
        return exam.getCourse().getCode() + "\n" + rooms.size() + " classrooms";
    }

    static boolean hasInvigilators(ExamSchedule s) {
        for (ScheduledExam exam : s.getExams()) {
            for (ClassroomAllocation allocation : exam.getAllocations()) {
                if (!allocation.getInvigilators().isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    static String statusText(int exams, int violations, boolean invigilators) {
        String text = exams + (exams == 1 ? " exam" : " exams") + " · ";
        if (violations == 0) {
            text += "no rule violations";
        } else {
            text += violations + (violations == 1 ? " rule violation" : " rule violations");
        }
        text += " · " + (invigilators ? "invigilators assigned" : "no invigilators assigned");
        return text;
    }

    static String detailsText(ScheduledExam exam) {
        StringBuilder text = new StringBuilder();
        text.append(exam.getCourse().getCode()).append(", ")
                .append(exam.getStartTime().format(TIME_FORMAT)).append("-")
                .append(exam.getEndTime().format(TIME_FORMAT)).append(", ")
                .append(exam.getStudents().size()).append(" students\n");
        for (ClassroomAllocation allocation : exam.getAllocations()) {
            text.append("\n").append(allocation.getClassroom().getName()).append(": ")
                    .append(allocation.getStudentCount()).append(" of ")
                    .append(allocation.getClassroom().getCapacity()).append(" seats\n");
            List<String> names = new ArrayList<>();
            for (Invigilator invigilator : allocation.getInvigilators()) {
                names.add(invigilator.getName());
            }
            text.append("Invigilators: ").append(names.isEmpty() ? "-" : String.join(", ", names)).append("\n");
            List<String> ids = new ArrayList<>();
            for (Student student : allocation.getStudents()) {
                ids.add(student.getId());
            }
            text.append("Students: ").append(String.join(", ", ids)).append("\n");
        }
        return text.toString();
    }
}
