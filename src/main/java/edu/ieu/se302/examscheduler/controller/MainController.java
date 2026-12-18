package edu.ieu.se302.examscheduler.controller;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

public class MainController {

    @FXML private StackPane contentArea;
    @FXML private Button dataButton;
    @FXML private Button recordsButton;
    @FXML private Button examPeriodButton;
    @FXML private Button scheduleButton;
    @FXML private Button settingsButton;
    @FXML private Label savedLabel;

    private Map<String, Parent> screens = new HashMap<>();
    private String currentScreen;

    @FXML
    public void initialize() {
        savedLabel.setText("Not saved yet");
        showScreen("Data");
    }

    @FXML
    private void onDataClicked() {
        showScreen("Data");
    }

    @FXML
    private void onRecordsClicked() {
        showScreen("Records");
    }

    @FXML
    private void onExamPeriodClicked() {
        showScreen("Exam Period");
    }

    @FXML
    private void onScheduleClicked() {
        showScreen("Schedule");
    }

    @FXML
    private void onSettingsClicked() {
        showScreen("Settings");
    }

    @FXML
    private void onHelpClicked() {
        HelpController.open(contentArea.getScene().getWindow()); // FR 22
    }

    public void showScreen(String name) {
        Parent screen = screens.get(name);
        if (screen == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(getFxmlFile(name)));
                screen = loader.load();
                // buttons keep their full text when the window is narrow; the rest of the screen scrolls
                for (javafx.scene.Node node : screen.lookupAll(".button")) {
                    ((javafx.scene.layout.Region) node).setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                }
                Object controller = loader.getController();
                if (controller instanceof DataController dataController) {
                    dataController.setMainController(this);
                }
                if (controller instanceof ExamPeriodController examPeriodController) {
                    examPeriodController.setMainController(this);
                }
                if (controller instanceof ScheduleController scheduleController) {
                    scheduleController.setMainController(this);
                }
                if (controller instanceof RecordsController recordsController) {
                    recordsController.setMainController(this);
                }
                if (controller instanceof SettingsController settingsController) {
                    settingsController.setMainController(this);
                }
            } catch (IOException e) {
                System.out.println("Could not open the screen: " + name);
                return;
            }
            screens.put(name, screen);
        }
        contentArea.getChildren().setAll(screen);
        currentScreen = name;
        updateMenu();
    }

    public static String getFxmlFile(String name) {
        String folder = "/edu/ieu/se302/examscheduler/view/";
        switch (name) {
            case "Data":
                return folder + "data.fxml";
            case "Records":
                return folder + "records.fxml";
            case "Exam Period":
                return folder + "exam-period.fxml";
            case "Schedule":
                return folder + "schedule.fxml";
            case "Settings":
                return folder + "settings.fxml";
            default:
                throw new IllegalArgumentException("Unknown screen: " + name);
        }
    }

    public String getCurrentScreen() {
        return currentScreen;
    }

    public void setLastSaved(LocalTime time) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("HH:mm");
        savedLabel.setText("Saved · " + time.format(format));
    }

    private void updateMenu() {
        setSelected(dataButton, currentScreen.equals("Data"));
        setSelected(recordsButton, currentScreen.equals("Records"));
        setSelected(examPeriodButton, currentScreen.equals("Exam Period"));
        setSelected(scheduleButton, currentScreen.equals("Schedule"));
        setSelected(settingsButton, currentScreen.equals("Settings"));
    }

    private void setSelected(Button button, boolean selected) {
        button.getStyleClass().remove("selected");
        if (selected) {
            button.getStyleClass().add("selected");
        }
    }
}
