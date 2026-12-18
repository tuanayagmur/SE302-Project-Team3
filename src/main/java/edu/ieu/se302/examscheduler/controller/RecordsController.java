package edu.ieu.se302.examscheduler.controller;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import edu.ieu.se302.examscheduler.logic.ScheduleUpdater;
import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.model.TimeSlot;
import edu.ieu.se302.examscheduler.storage.DataRepository;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The Records screen: view, add, edit and delete courses, students, classrooms and invigilators (FR 2, 14),
 * with the exam duration and difficulty of a course (FR 5, 13), its fixed time slot (FR 9) and needed
 * classroom features (FR 12), the features of a classroom (FR 11), and the time slots in which a classroom
 * or an invigilator is unavailable (FR 10, 15).
 *
 * <p>Every change is saved at once through {@link DataRepository#saveData} and marks the schedule as outdated
 * (FR 26).
 */
public class RecordsController {

    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("EEE dd.MM.yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML private VBox root;
    @FXML private TextField searchField;
    @FXML private TabPane tabs;
    @FXML private Tab coursesTab;
    @FXML private Tab studentsTab;
    @FXML private Tab classroomsTab;
    @FXML private Tab invigilatorsTab;
    @FXML private TableView<Course> courseTable;
    @FXML private TableView<Student> studentTable;
    @FXML private TableView<Classroom> classroomTable;
    @FXML private TableView<Invigilator> invigilatorTable;
    @FXML private Label messageLabel;

    private DataRepository repository;
    private MainController mainController;
    private ExamPeriod period;
    private final Map<String, Course> courses = new LinkedHashMap<>();
    private final Map<String, Student> students = new LinkedHashMap<>();
    private final Map<String, Classroom> classrooms = new LinkedHashMap<>();
    private final Map<String, Invigilator> invigilators = new LinkedHashMap<>();

    @FXML
    public void initialize() {
        repository = new DataRepository();

        column(courseTable, "Course", 140, Course::getCode);
        column(courseTable, "Students", 80, c -> String.valueOf(c.getStudentCount()));
        column(courseTable, "Duration (min)", 110, c -> String.valueOf(c.getExamDuration()));
        column(courseTable, "Difficulty", 80, c -> String.valueOf(c.getDifficultyLevel()));
        column(courseTable, "Needs", 140, c -> String.join(", ", c.getRequiredFeatures()));
        column(courseTable, "Fixed time slot", 260, c -> slotText(c.getFixedTimeSlot()));

        column(studentTable, "Student", 140, Student::getId);
        column(studentTable, "Courses", 520, s -> String.join(", ", s.getCourses().stream().map(Course::getCode).toList()));

        column(classroomTable, "Classroom", 140, Classroom::getName);
        column(classroomTable, "Capacity", 80, c -> String.valueOf(c.getCapacity()));
        column(classroomTable, "Features", 160, c -> String.join(", ", c.getFeatures()));
        column(classroomTable, "Unavailable", 380, c -> slotsText(c.getUnavailableTimeSlots()));

        column(invigilatorTable, "Invigilator", 180, Invigilator::getName);
        column(invigilatorTable, "Unavailable", 520, i -> slotsText(i.getUnavailableTimeSlots()));

        onDoubleClick(courseTable, this::editCourse);
        onDoubleClick(studentTable, this::editStudent);
        onDoubleClick(classroomTable, this::editClassroom);
        onDoubleClick(invigilatorTable, this::editInvigilator);

        searchField.textProperty().addListener((obs, old, text) -> showTables());
        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                reload();
            }
        });
    }

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    /** Loads all records from the database again. */
    public void reload() {
        try {
            period = repository.loadExamPeriod();
            courses.clear();
            students.clear();
            classrooms.clear();
            invigilators.clear();
            for (Object o : repository.loadCurrentData(FileType.ATTENDANCE)) {
                Course course = (Course) o;
                courses.put(course.getCode(), course);
                for (Student student : course.getStudents()) {
                    students.put(student.getId(), student);
                }
            }
            for (Object o : repository.loadCurrentData(FileType.STUDENTS)) {
                Student student = (Student) o;
                students.putIfAbsent(student.getId(), student);
            }
            for (Object o : repository.loadCurrentData(FileType.CLASSROOMS)) {
                classrooms.put(((Classroom) o).getName(), (Classroom) o);
            }
            for (Object o : repository.loadCurrentData(FileType.INVIGILATORS)) {
                invigilators.put(((Invigilator) o).getName(), (Invigilator) o);
            }
        } catch (RuntimeException e) {
            showMessage("The saved data could not be loaded: " + e.getMessage(), true);
        }
        showTables();
    }

    private void showTables() {
        String text = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        show(courseTable, courses.values(), c -> c.getCode()
                + " " + String.join(" ", c.getStudents().stream().map(Student::getId).toList()), text);
        show(studentTable, students.values(), s -> s.getId()
                + " " + String.join(" ", s.getCourses().stream().map(Course::getCode).toList()), text);
        show(classroomTable, classrooms.values(), Classroom::getName, text);
        show(invigilatorTable, invigilators.values(), Invigilator::getName, text);
        coursesTab.setText("Courses (" + courses.size() + ")");
        studentsTab.setText("Students (" + students.size() + ")");
        classroomsTab.setText("Classrooms (" + classrooms.size() + ")");
        invigilatorsTab.setText("Invigilators (" + invigilators.size() + ")");
    }

    // ------------------------------------------------------------------ buttons

    @FXML
    public void onAdd() {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        if (tab == coursesTab) {
            editCourse(null);
        } else if (tab == studentsTab) {
            editStudent(null);
        } else if (tab == classroomsTab) {
            editClassroom(null);
        } else {
            editInvigilator(null);
        }
    }

    @FXML
    public void onEdit() {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        Object selected = selectedTable().getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Choose a row first", true);
        } else if (tab == coursesTab) {
            editCourse((Course) selected);
        } else if (tab == studentsTab) {
            editStudent((Student) selected);
        } else if (tab == classroomsTab) {
            editClassroom((Classroom) selected);
        } else {
            editInvigilator((Invigilator) selected);
        }
    }

    @FXML
    public void onDelete() {
        Object selected = selectedTable().getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Choose a row first", true);
            return;
        }
        String name = nameOf(selected);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Delete " + name + "? This cannot be undone.");
        alert.setTitle("Delete");
        alert.setHeaderText(null);
        Optional<ButtonType> answer = alert.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        if (selected instanceof Course course) {
            Map<String, Course> rest = new LinkedHashMap<>(courses);
            rest.remove(course.getCode());
            save(name + " was deleted", () -> repository.saveData(FileType.COURSES, new ArrayList<>(rest.values())));
        } else if (selected instanceof Student student) {
            List<Object> rest = new ArrayList<>();
            students.values().stream().filter(s -> s != student).forEach(rest::add);
            save(name + " was deleted", () -> repository.saveData(FileType.STUDENTS, rest));
        } else if (selected instanceof Classroom classroom) {
            List<Object> rest = new ArrayList<>();
            classrooms.values().stream().filter(c -> c != classroom).forEach(rest::add);
            save(name + " was deleted", () -> repository.saveData(FileType.CLASSROOMS, rest));
        } else if (selected instanceof Invigilator invigilator) {
            List<Object> rest = new ArrayList<>();
            invigilators.values().stream().filter(i -> i != invigilator).forEach(rest::add);
            save(name + " was deleted", () -> repository.saveData(FileType.INVIGILATORS, rest));
        }
    }

    // ------------------------------------------------------------------ courses

    private void editCourse(Course course) {
        boolean isNew = course == null;
        TextField code = new TextField(isNew ? "" : course.getCode());
        code.setDisable(!isNew);
        Spinner<Integer> duration = new Spinner<>(10, 600, isNew ? defaultDuration() : course.getExamDuration(), 10);
        duration.setEditable(true);
        ChoiceBox<Integer> difficulty = new ChoiceBox<>(FXCollections.observableArrayList(1, 2, 3));
        difficulty.setValue(isNew ? 1 : course.getDifficultyLevel());
        TextField needs = new TextField(isNew ? "" : String.join(", ", course.getRequiredFeatures()));
        needs.setPromptText("for example: Computers");
        ComboBox<String> fixed = new ComboBox<>();
        Map<String, TimeSlot> slotByText = new LinkedHashMap<>();
        fixed.getItems().add("None");
        for (TimeSlot slot : periodSlots()) {
            slotByText.put(slotText(slot), slot);
            fixed.getItems().add(slotText(slot));
        }
        fixed.setValue(isNew || course.getFixedTimeSlot() == null ? "None" : slotText(course.getFixedTimeSlot()));
        fixed.setDisable(period == null);
        TextArea studentIds = new TextArea(isNew ? "" : String.join(", ", course.getStudents().stream().map(Student::getId).toList()));
        studentIds.setWrapText(true);
        studentIds.setPrefRowCount(5);

        GridPane form = form();
        form.addRow(0, new Label("Course code"), code);
        form.addRow(1, new Label("Exam duration (minutes)"), duration);
        form.addRow(2, new Label("Difficulty (1-3)"), difficulty);
        form.addRow(3, new Label("Needs classroom features"), needs);
        form.addRow(4, new Label("Fixed time slot"), fixed);
        form.addRow(5, new Label("Students (IDs)"), studentIds);
        if (period == null) {
            form.add(hint("Save the exam period to choose a fixed time slot."), 1, 6);
        }

        if (!showForm(isNew ? "Add a course" : "Edit " + course.getCode(), form)) {
            return;
        }
        String newCode = code.getText().trim();
        String error = checkName(newCode, "course code", isNew && courses.containsKey(newCode));
        List<String> ids = splitList(studentIds.getText());
        List<String> unknown = ids.stream().filter(id -> !students.containsKey(id)).toList();
        if (error == null && !unknown.isEmpty()) {
            error = "Unknown student ID(s): " + String.join(", ", unknown) + ". Add the students first.";
        }
        if (error != null) {
            showMessage(error, true);
            return;
        }

        Course edited = new Course(newCode, duration.getValue());
        edited.setDifficultyLevel(difficulty.getValue());
        splitList(needs.getText()).forEach(edited::addRequiredFeature);
        edited.setFixedTimeSlot(slotByText.get(fixed.getValue()));
        Map<String, Course> all = new LinkedHashMap<>(courses);
        all.put(newCode, edited);
        Map<String, List<String>> enrolments = enrolments();
        enrolments.put(newCode, ids);
        save(newCode + " was saved", () -> {
            repository.saveData(FileType.COURSES, new ArrayList<>(all.values()));
            repository.saveData(FileType.ATTENDANCE, attendance(all, enrolments));
        });
    }

    // ------------------------------------------------------------------ students

    private void editStudent(Student student) {
        boolean isNew = student == null;
        TextField id = new TextField(isNew ? "" : student.getId());
        id.setDisable(!isNew);
        TextArea courseCodes = new TextArea(isNew ? "" : String.join(", ", student.getCourses().stream().map(Course::getCode).toList()));
        courseCodes.setWrapText(true);
        courseCodes.setPrefRowCount(3);

        GridPane form = form();
        form.addRow(0, new Label("Student ID"), id);
        form.addRow(1, new Label("Courses (codes)"), courseCodes);
        if (!showForm(isNew ? "Add a student" : "Edit " + student.getId(), form)) {
            return;
        }
        String newId = id.getText().trim();
        String error = checkName(newId, "student ID", isNew && students.containsKey(newId));
        List<String> codes = splitList(courseCodes.getText());
        List<String> unknown = codes.stream().filter(c -> !courses.containsKey(c)).toList();
        if (error == null && !unknown.isEmpty()) {
            error = "Unknown course(s): " + String.join(", ", unknown) + ". Add the courses first.";
        }
        if (error != null) {
            showMessage(error, true);
            return;
        }

        List<Object> allStudents = new ArrayList<>(students.values());
        if (isNew) {
            allStudents.add(new Student(newId));
        }
        Map<String, List<String>> enrolments = enrolments();
        for (Map.Entry<String, List<String>> e : enrolments.entrySet()) {
            e.getValue().remove(newId);
            if (codes.contains(e.getKey())) {
                e.getValue().add(newId);
            }
        }
        save(newId + " was saved", () -> {
            repository.saveData(FileType.STUDENTS, allStudents);
            repository.saveData(FileType.ATTENDANCE, attendance(courses, enrolments));
        });
    }

    // ------------------------------------------------------------------ classrooms

    private void editClassroom(Classroom classroom) {
        boolean isNew = classroom == null;
        TextField name = new TextField(isNew ? "" : classroom.getName());
        name.setDisable(!isNew);
        Spinner<Integer> capacity = new Spinner<>(1, 2000, isNew ? 40 : classroom.getCapacity(), 5);
        capacity.setEditable(true);
        TextField features = new TextField(isNew ? "" : String.join(", ", classroom.getFeatures()));
        features.setPromptText("for example: Computers");
        ListView<TimeSlot> unavailable = slotList(isNew ? List.of() : classroom.getUnavailableTimeSlots());

        GridPane form = form();
        form.addRow(0, new Label("Classroom"), name);
        form.addRow(1, new Label("Capacity"), capacity);
        form.addRow(2, new Label("Features"), features);
        form.addRow(3, new Label("Unavailable time slots"), unavailable);
        form.add(hint(period == null ? "Save the exam period to choose time slots."
                : "Hold Ctrl (Cmd on a Mac) to choose more than one time slot."), 1, 4);
        if (!showForm(isNew ? "Add a classroom" : "Edit " + classroom.getName(), form)) {
            return;
        }
        String newName = name.getText().trim();
        String error = checkName(newName, "classroom name", isNew && classrooms.containsKey(newName));
        if (error != null) {
            showMessage(error, true);
            return;
        }
        Classroom edited = new Classroom(newName, capacity.getValue());
        splitList(features.getText()).forEach(edited::addFeature);
        unavailable.getSelectionModel().getSelectedItems().forEach(edited::addUnavailableTimeSlot);
        Map<String, Classroom> all = new LinkedHashMap<>(classrooms);
        all.put(newName, edited);
        save(newName + " was saved", () -> repository.saveData(FileType.CLASSROOMS, new ArrayList<>(all.values())));
    }

    // ------------------------------------------------------------------ invigilators

    private void editInvigilator(Invigilator invigilator) {
        boolean isNew = invigilator == null;
        TextField name = new TextField(isNew ? "" : invigilator.getName());
        name.setDisable(!isNew);
        ListView<TimeSlot> unavailable = slotList(isNew ? List.of() : invigilator.getUnavailableTimeSlots());

        GridPane form = form();
        form.addRow(0, new Label("Invigilator"), name);
        form.addRow(1, new Label("Unavailable time slots"), unavailable);
        form.add(hint(period == null ? "Save the exam period to choose time slots."
                : "Hold Ctrl (Cmd on a Mac) to choose more than one time slot."), 1, 2);
        if (!showForm(isNew ? "Add an invigilator" : "Edit " + invigilator.getName(), form)) {
            return;
        }
        String newName = name.getText().trim();
        String error = checkName(newName, "invigilator name", isNew && invigilators.containsKey(newName));
        if (error != null) {
            showMessage(error, true);
            return;
        }
        Invigilator edited = new Invigilator(newName);
        unavailable.getSelectionModel().getSelectedItems().forEach(edited::addUnavailableTimeSlot);
        Map<String, Invigilator> all = new LinkedHashMap<>(invigilators);
        all.put(newName, edited);
        save(newName + " was saved", () -> repository.saveData(FileType.INVIGILATORS, new ArrayList<>(all.values())));
    }

    // ------------------------------------------------------------------ helpers

    /** Saves, marks the schedule outdated (FR 26) and loads the records again. */
    private void save(String okText, Runnable action) {
        try {
            action.run();
            new ScheduleUpdater(repository).onDataChanged();
        } catch (RuntimeException e) {
            showMessage("The change could not be saved: " + e.getMessage(), true);
            reload();
            return;
        }
        if (mainController != null) {
            mainController.setLastSaved(LocalTime.now());
        }
        reload();
        showMessage(okText, false);
    }

    /** The students of each course, by course code and student ID. */
    private Map<String, List<String>> enrolments() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Course course : courses.values()) {
            result.put(course.getCode(), new ArrayList<>(course.getStudents().stream().map(Student::getId).toList()));
        }
        return result;
    }

    /** New course objects with their students, for saving the attendance lists. */
    private List<Object> attendance(Map<String, Course> all, Map<String, List<String>> enrolments) {
        Map<String, Student> fresh = new LinkedHashMap<>();
        List<Object> result = new ArrayList<>();
        for (Course course : all.values()) {
            Course copy = new Course(course.getCode(), course.getExamDuration());
            for (String id : enrolments.getOrDefault(course.getCode(), List.of())) {
                copy.addStudent(fresh.computeIfAbsent(id, Student::new));
            }
            result.add(copy);
        }
        return result;
    }

    private int defaultDuration() {
        return period == null ? 120 : period.getDefaultExamDuration();
    }

    private List<TimeSlot> periodSlots() {
        return period == null ? List.of() : period.getTimeSlots();
    }

    private ListView<TimeSlot> slotList(List<TimeSlot> selected) {
        ListView<TimeSlot> list = new ListView<>(FXCollections.observableArrayList(periodSlots()));
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setPrefHeight(180);
        list.setCellFactory(v -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(TimeSlot slot, boolean empty) {
                super.updateItem(slot, empty);
                setText(empty || slot == null ? null : slotText(slot));
            }
        });
        for (TimeSlot slot : selected) {
            list.getSelectionModel().select(slot);
        }
        list.setDisable(period == null);
        return list;
    }

    private TableView<?> selectedTable() {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        if (tab == coursesTab) {
            return courseTable;
        } else if (tab == studentsTab) {
            return studentTable;
        } else if (tab == classroomsTab) {
            return classroomTable;
        }
        return invigilatorTable;
    }

    private boolean showForm(String title, GridPane form) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (root.getScene() != null) {
            dialog.initOwner(root.getScene().getWindow());
        }
        Optional<ButtonType> answer = dialog.showAndWait();
        return answer.isPresent() && answer.get() == ButtonType.OK;
    }

    private static GridPane form() {
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.setPadding(new Insets(10));
        form.setPrefWidth(640);
        // the labels keep their full width; the fields take the rest of the dialog
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints fields = new ColumnConstraints();
        fields.setHgrow(Priority.ALWAYS);
        fields.setFillWidth(true);
        form.getColumnConstraints().addAll(labels, fields);
        return form;
    }

    private static Label hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("hint-text");
        label.setWrapText(true);
        return label;
    }

    private void showMessage(String text, boolean error) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().setAll("label", error ? "error-text" : "ok-text");
    }

    private static <T> void column(TableView<T> table, String title, double width, Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new SimpleStringProperty(value.apply(cell.getValue())));
        table.getColumns().add(column);
    }

    private static <T> void onDoubleClick(TableView<T> table, java.util.function.Consumer<T> action) {
        table.setRowFactory(t -> {
            TableRow<T> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    action.accept(row.getItem());
                }
            });
            return row;
        });
    }

    /** Shows the records that contain the search text (FR 18); the columns can still be sorted. */
    private static <T> void show(TableView<T> table, java.util.Collection<T> items, Function<T, String> text, String search) {
        FilteredList<T> filtered = new FilteredList<>(FXCollections.observableArrayList(items));
        filtered.setPredicate(item -> search.isEmpty() || text.apply(item).toLowerCase(Locale.ROOT).contains(search));
        SortedList<T> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
    }

    private static String nameOf(Object record) {
        if (record instanceof Course c) {
            return c.getCode();
        } else if (record instanceof Student s) {
            return s.getId();
        } else if (record instanceof Classroom c) {
            return c.getName();
        }
        return ((Invigilator) record).getName();
    }

    /** Returns an error text, or null if the name can be used. */
    static String checkName(String name, String what, boolean exists) {
        if (name.isEmpty()) {
            return "The " + what + " cannot be empty";
        }
        for (char c : new char[] {';', ',', '[', ']', '\'', '"'}) {
            if (name.indexOf(c) >= 0) {
                return "The " + what + " cannot contain the character " + c;
            }
        }
        if (exists) {
            return "The " + what + " " + name + " already exists";
        }
        return null;
    }

    /** Splits "a, b c;d" into [a, b, c, d] without repeats. */
    static List<String> splitList(String text) {
        Set<String> items = new LinkedHashSet<>();
        if (text != null) {
            for (String part : text.split("[,;\\s\\[\\]'\"]+")) {
                if (!part.isBlank()) {
                    items.add(part.trim());
                }
            }
        }
        return new ArrayList<>(items);
    }

    static String slotText(TimeSlot slot) {
        if (slot == null) {
            return "";
        }
        return slot.getDate().format(SLOT_FORMAT) + " · Slot " + slot.getSlotNumber() + " ("
                + slot.getStartTime().format(TIME_FORMAT) + "-" + slot.getEndTime().format(TIME_FORMAT) + ")";
    }

    static String slotsText(List<TimeSlot> slots) {
        List<String> parts = new ArrayList<>();
        for (TimeSlot slot : slots) {
            parts.add(slotText(slot));
        }
        return String.join("; ", parts);
    }
}
