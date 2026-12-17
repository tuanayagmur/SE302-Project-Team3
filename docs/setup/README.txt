EXAM SCHEDULER 1.0.0 - INSTALLATION AND USER GUIDE
SE302 Principles of Software Engineering - Section 1, Team 3
Tuana Yagmur, Umut Kanpalta, Orhan User, Eljan Abbasli

Exam Scheduler creates exam schedules for the Student Affairs Office. It runs on
Windows 10 and Windows 11 (64-bit). Java does not have to be installed: the setup
file contains everything the program needs.


1. INSTALLING
-------------
1. Double-click ExamScheduler-Setup-1.0.0.exe.
   If Windows shows "Windows protected your PC", click "More info" and then
   "Run anyway". The file is not signed with a paid certificate, so Windows
   does not know its publisher.
2. Click Next. You can keep the suggested folder or choose another one.
3. Choose whether a desktop shortcut should be created and click Install.
4. Click Finish.

The program is installed for the current user only, so administrator rights are
not needed. It is installed in C:\Users\<your name>\AppData\Local\Exam Scheduler
unless you chose another folder. This guide is copied into that folder too.

Without installing: unzip ExamScheduler-Portable-1.0.0.zip and double-click
"Exam Scheduler.exe" in the folder "Exam Scheduler".


2. STARTING
-----------
Start Menu > Exam Scheduler, or the desktop shortcut.


3. FIRST STEPS
--------------
The menu on the left opens the screens. The Help button at the bottom of the
menu opens the full help with every screen, file format and error message.

1. Data: import the input files in this order: courses, students, attendance
   lists, exam durations. Classrooms and invigilators can be imported at any
   time. Click Continue after each file to save it.
2. Exam Period: enter the first and last day, the days without exams and the
   time slots of a day, then click Save.
3. Settings (optional): changeover time, default exam duration and the
   invigilator rules.
4. Records (optional): view, add, change or delete courses, students,
   classrooms and invigilators; set a fixed time slot, the difficulty or the
   needed classroom features of a course, and mark classrooms or invigilators
   as unavailable.
5. Schedule: click Generate. Use View to see the schedule by day, classroom,
   course or student and the search box to find an exam. Drag an exam to move
   it to another slot, or click it to change its classrooms.
6. Export CSV, Save as PDF or Print.


4. WHERE THE DATA IS KEPT
-------------------------
All data is saved in C:\Users\<your name>\ExamScheduler\exam_scheduler.db.
To make a backup, close the program and copy this file. Uninstalling the
program does not delete it, so the data is still there after a reinstall.


5. UPDATING AND UNINSTALLING
----------------------------
To update, run the setup file of the new version; it replaces the old version.
To uninstall: Settings > Apps > Installed apps > Exam Scheduler > Uninstall.


6. BUILDING FROM THE SOURCE CODE
--------------------------------
Requirements: JDK 21 and Maven 3.9 or newer.
  mvn clean javafx:run    start the program
  mvn test                run the tests
The setup file is made by the GitHub Actions workflow "Windows setup file"
(.github/workflows/windows-setup.yml) with jpackage and WiX Toolset 3.
