package edu.ieu.se302.examscheduler;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Starts Exam Scheduler and opens the main window.
 * The main window itself (menu and screens) is built in T15.
 */
public class ExamSchedulerApp extends Application {

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("view/main.fxml"));
        Parent root = loader.load();
        stage.setTitle("Exam Scheduler");
        stage.setScene(new Scene(root, 1000, 650));
        // below this size the menu and the screens would not fit; larger content scrolls
        stage.setMinWidth(760);
        stage.setMinHeight(520);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
