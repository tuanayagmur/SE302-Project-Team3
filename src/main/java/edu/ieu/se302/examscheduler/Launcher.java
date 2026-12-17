package edu.ieu.se302.examscheduler;

/**
 * Entry point of the installed application (NFR 3).
 *
 * <p>The setup file starts the program from a normal jar with JavaFX on the class path. Java only starts
 * a JavaFX application from the class path if the main class does not extend Application, so this
 * class starts {@link ExamSchedulerApp}.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        ExamSchedulerApp.main(args);
    }
}
