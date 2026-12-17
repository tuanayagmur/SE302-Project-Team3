# Exam Scheduler

SE302 Principles of Software Engineering – Section 1, Team 3
Tuana Yağmur · Umut Kanpalta · Orhan User · Eljan Abbasli

A Windows desktop application that creates exam schedules for the Student Affairs Office.
The design is in `docs/` (class diagrams, architecture, algorithm).

## Installing on Windows
Download `ExamScheduler-Setup-1.0.0.exe` from the latest GitHub Release and run it. No administrator rights and no Java installation are needed. The steps are in [docs/setup/README.txt](docs/setup/README.txt) and on the wiki page.

The setup file is made by the GitHub Actions workflow **Windows setup file** (`.github/workflows/windows-setup.yml`) with `jpackage`. Run it from the Actions tab, or push a tag such as `v1.0.0` to attach the setup file to the release of that tag.

## Requirements for building
- JDK 21
- Maven 3.9 or newer

## Build and run
```
mvn clean javafx:run    # start the application
mvn test                # run the tests
```

## Project structure
```
src/main/java/edu/ieu/se302/examscheduler/
  ExamSchedulerApp.java   starts the application
  controller/             one controller per screen
  model/                  data classes
  logic/                  import, scheduling, checking, updating, invigilators, export
  storage/                DataRepository (SQLite)
src/main/resources/edu/ieu/se302/examscheduler/view/
  *.fxml                  screens
```
