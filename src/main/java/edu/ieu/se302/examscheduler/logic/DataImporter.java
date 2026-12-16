package edu.ieu.se302.examscheduler.logic;

import edu.ieu.se302.examscheduler.model.Classroom;
import edu.ieu.se302.examscheduler.model.Course;
import edu.ieu.se302.examscheduler.model.ExamPeriod;
import edu.ieu.se302.examscheduler.model.FileType;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.Student;
import edu.ieu.se302.examscheduler.storage.DataRepository;

import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and checks one input file at a time (FR 1, 3, 6, 14, 23, 24, 25). The formats are in Appendix A of the
 * Requirements Document.
 *
 * <ol>
 *   <li>{@link #importFile} reads the file, ignores the title line, empty lines and extra spaces (FR 23) and checks
 *       every record. It returns all problems with file name, line and cause (FR 24). Nothing is saved.</li>
 *   <li>If there are no problems, {@link #getChangeSummary} tells how many records will be added, changed and
 *       removed (FR 25).</li>
 *   <li>Only {@link #confirmSave} saves the data, when the user has confirmed (FR 3, 25). Then
 *       {@code ScheduleUpdater.onDataChanged()} must be called (FR 26).</li>
 * </ol>
 *
 * <p>The checks use the data that is already saved: the exam durations and the attendance lists can only use
 * courses and students that were imported before. The order of the imports is therefore: courses, students,
 * attendance lists, exam durations. Classrooms and invigilators can be imported at any time.
 */
public class DataImporter {

    /** Used for new courses if no exam period with a default duration is saved yet (same as ExamPeriod). */
    private static final int DEFAULT_EXAM_DURATION = 120;
    /** At most this many unknown student IDs are named in one message. */
    private static final int MAX_NAMED_IDS = 10;

    private final DataRepository repository;

    private FileType pendingType;
    private List<Object> pendingData;
    private ChangeSummary pendingSummary;

    public DataImporter(DataRepository repository) {
        this.repository = repository;
    }

    /**
     * Reads the file and checks it. If there is any problem, nothing is kept and {@link #confirmSave} cannot be
     * called. If the list of problems is empty, the data waits for {@link #confirmSave}.
     *
     * @return all problems of the file in the order of their lines; an empty list if the file is valid
     */
    public List<ImportError> importFile(File file, FileType type) {
        pendingType = null;
        pendingData = null;
        pendingSummary = null;

        List<ImportError> errors = new ArrayList<>();
        String name = file == null ? "(no file)" : file.getName();
        List<Line> lines = readLines(file, name, errors);
        if (lines == null) {
            return errors;
        }
        if (lines.isEmpty()) {
            errors.add(new ImportError(name, 0, "The file has no records (only a title or empty lines)"));
            return errors;
        }

        Parsed parsed = switch (type) {
            case COURSES -> parseCourses(name, lines, errors);
            case STUDENTS -> parseStudents(name, lines, errors);
            case CLASSROOMS -> parseClassrooms(name, lines, errors);
            case ATTENDANCE -> parseAttendance(name, lines, errors);
            case DURATIONS -> parseDurations(name, lines, errors);
            case INVIGILATORS -> parseInvigilators(name, lines, errors);
        };

        if (errors.isEmpty()) {
            pendingType = type;
            pendingData = parsed.data();
            pendingSummary = parsed.summary();
        }
        return errors;
    }

    /** How many records the checked file adds, changes and removes; null if no checked file is waiting (FR 25). */
    public ChangeSummary getChangeSummary() {
        return pendingSummary;
    }

    /**
     * Saves the data of the last file that {@link #importFile} checked without problems. It replaces the data
     * that was imported before for this file type (FR 3). Call it only after the user has confirmed (FR 25).
     *
     * @throws IllegalStateException if no file without problems is waiting
     */
    public void confirmSave() {
        if (pendingType == null) {
            throw new IllegalStateException("There is no checked file to save. Import a file and fix all its problems first.");
        }
        repository.saveData(pendingType, pendingData);
        pendingType = null;
        pendingData = null;
        pendingSummary = null;
    }

    // ------------------------------------------------------------------ reading the file

    /** A line with a text that is not empty, and its number in the file. */
    private record Line(int number, String text) {
    }

    /** The checked data and the changes it makes. */
    private record Parsed(List<Object> data, ChangeSummary summary) {
    }

    /**
     * Returns the lines after the title line without the empty ones (FR 23), or null if the file cannot be read.
     * The title is the first line that is not empty, except in a file that starts directly with a course
     * code and its list of students (like the sample attendance file).
     */
    private List<Line> readLines(File file, String name, List<ImportError> errors) {
        if (file == null || !file.isFile()) {
            errors.add(new ImportError(name, 0, "The file does not exist"));
            return null;
        }
        List<String> raw;
        try {
            raw = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            errors.add(new ImportError(name, 0, "The file is not a UTF-8 text file"));
            return null;
        } catch (IOException e) {
            errors.add(new ImportError(name, 0, "The file cannot be read: " + e.getMessage()));
            return null;
        }
        List<Line> lines = new ArrayList<>();
        boolean titleSkipped = false;
        for (int i = 0; i < raw.size(); i++) {
            String text = clean(i == 0 ? raw.get(i).replace("﻿", "") : raw.get(i));
            if (text.isEmpty()) {
                continue;
            }
            if (!titleSkipped) {
                titleSkipped = true;
                // The attendance file has no title: its first line is already a course code,
                // followed by a list of students in brackets.
                if (!startsWithList(raw, i + 1)) {
                    continue;
                }
            }
            lines.add(new Line(i + 1, text));
        }
        return lines;
    }

    /** True if the first line that is not empty, from the given index on, is a list in brackets. */
    private static boolean startsWithList(List<String> raw, int from) {
        for (int i = from; i < raw.size(); i++) {
            String text = clean(raw.get(i));
            if (!text.isEmpty()) {
                return text.startsWith("[");
            }
        }
        return false;
    }

    /** Removes extra spaces at the start and the end, also the non-breaking spaces that Excel and Word add. */
    private static String clean(String text) {
        return text.replace(' ', ' ').strip();
    }

    // ------------------------------------------------------------------ the six file types

    private Parsed parseCourses(String file, List<Line> lines, List<ImportError> errors) {
        Map<String, Course> current = coursesByCode();
        List<String> codes = singleValues(file, lines, "course code", ";,[]'\"", errors);
        int defaultDuration = defaultExamDuration();
        List<Object> data = new ArrayList<>();
        for (String code : codes) {
            // A course that is already saved keeps its duration, difficulty, features and fixed time slot.
            data.add(current.containsKey(code) ? current.get(code) : new Course(code, defaultDuration));
        }
        return new Parsed(data, compareKeys(new HashSet<>(codes), current.keySet()));
    }

    private Parsed parseStudents(String file, List<Line> lines, List<ImportError> errors) {
        Set<String> current = studentIds();
        List<String> ids = singleValues(file, lines, "student ID", ";,[]'\"", errors);
        List<Object> data = new ArrayList<>();
        for (String id : ids) {
            data.add(new Student(id));
        }
        return new Parsed(data, compareKeys(new HashSet<>(ids), current));
    }

    private Parsed parseInvigilators(String file, List<Line> lines, List<ImportError> errors) {
        Map<String, Invigilator> current = new LinkedHashMap<>();
        for (Object o : repository.loadCurrentData(FileType.INVIGILATORS)) {
            Invigilator invigilator = (Invigilator) o;
            current.put(invigilator.getName(), invigilator);
        }
        List<String> names = singleValues(file, lines, "invigilator name", ";[]", errors);
        List<Object> data = new ArrayList<>();
        for (String name : names) {
            // An invigilator who is already saved keeps the unavailable time slots.
            data.add(current.containsKey(name) ? current.get(name) : new Invigilator(name));
        }
        return new Parsed(data, compareKeys(new HashSet<>(names), current.keySet()));
    }

    private Parsed parseClassrooms(String file, List<Line> lines, List<ImportError> errors) {
        Map<String, Classroom> current = new LinkedHashMap<>();
        for (Object o : repository.loadCurrentData(FileType.CLASSROOMS)) {
            Classroom classroom = (Classroom) o;
            current.put(classroom.getName(), classroom);
        }
        Map<String, Integer> firstLine = new HashMap<>();
        List<Object> data = new ArrayList<>();
        int added = 0;
        int changed = 0;
        Set<String> names = new HashSet<>();
        for (Line line : lines) {
            String[] parts = splitPair(line.text());
            if (parts == null) {
                errors.add(new ImportError(file, line.number(),
                        "A classroom line must be 'name;capacity', for example Classroom_01;40"));
                continue;
            }
            String name = parts[0];
            boolean valid = true;
            if (name.isEmpty()) {
                errors.add(new ImportError(file, line.number(), "The classroom name is empty"));
                valid = false;
            } else if (firstLine.putIfAbsent(name, line.number()) != null) {
                errors.add(new ImportError(file, line.number(),
                        "The classroom '" + name + "' is listed twice (first on line " + firstLine.get(name) + ")"));
                valid = false;
            }
            Integer capacity = wholeNumber(file, line.number(), "capacity", parts[1], errors);
            if (!valid || capacity == null) {
                continue;
            }
            names.add(name);
            Classroom classroom = current.get(name);
            if (classroom == null) {
                classroom = new Classroom(name, capacity);
                added++;
            } else if (classroom.getCapacity() != capacity) {
                classroom.setCapacity(capacity);
                changed++;
            }
            data.add(classroom);
        }
        int removed = (int) current.keySet().stream().filter(n -> !names.contains(n)).count();
        return new Parsed(data, new ChangeSummary(added, changed, removed));
    }

    private Parsed parseDurations(String file, List<Line> lines, List<ImportError> errors) {
        Map<String, Course> current = coursesByCode();
        Map<String, Integer> firstLine = new HashMap<>();
        List<Object> data = new ArrayList<>();
        int changed = 0;
        for (Line line : lines) {
            String[] parts = splitPair(line.text());
            if (parts == null) {
                errors.add(new ImportError(file, line.number(),
                        "A duration line must be 'course code;minutes', for example CourseCode_01;90"));
                continue;
            }
            String code = parts[0];
            boolean valid = true;
            if (code.isEmpty()) {
                errors.add(new ImportError(file, line.number(), "The course code is empty"));
                valid = false;
            } else if (!current.containsKey(code)) {
                errors.add(new ImportError(file, line.number(),
                        "Unknown course '" + code + "' (import the list of courses first)"));
                valid = false;
            } else if (firstLine.putIfAbsent(code, line.number()) != null) {
                errors.add(new ImportError(file, line.number(),
                        "The course '" + code + "' is listed twice (first on line " + firstLine.get(code) + ")"));
                valid = false;
            }
            Integer minutes = wholeNumber(file, line.number(), "exam duration", parts[1], errors);
            if (!valid || minutes == null) {
                continue;
            }
            Course course = current.get(code);
            if (course.getExamDuration() != minutes) {
                course.setExamDuration(minutes);
                changed++;
            }
            data.add(course);
        }
        // A duration file never adds or removes courses.
        return new Parsed(data, new ChangeSummary(0, changed, 0));
    }

    /**
     * The attendance file has one block per course: a line with the course code and a line with its students in
     * square brackets, for example {@code ['Std_ID_170', 'Std_ID_077']}. Empty lines between the blocks are ignored.
     */
    private Parsed parseAttendance(String file, List<Line> lines, List<ImportError> errors) {
        Map<String, Course> currentCourses = coursesByCode();
        Set<String> knownStudents = studentIds();
        Map<String, Student> students = new HashMap<>();
        Map<String, Set<String>> before = new HashMap<>();
        for (Course course : currentCourses.values()) {
            Set<String> ids = new HashSet<>();
            course.getStudents().forEach(s -> ids.add(s.getId()));
            if (!ids.isEmpty()) {
                before.put(course.getCode(), ids);
            }
        }

        Map<String, Integer> firstLine = new HashMap<>();
        Map<String, Set<String>> after = new LinkedHashMap<>();
        List<Object> data = new ArrayList<>();
        Course block = null;
        String blockCode = null;
        int blockLine = 0;
        boolean blockHasList = false;

        for (Line line : lines) {
            if (!line.text().startsWith("[")) {
                if (blockCode != null && !blockHasList) {
                    errors.add(new ImportError(file, blockLine, "The course '" + blockCode + "' has no list of students"));
                }
                blockCode = line.text();
                blockLine = line.number();
                blockHasList = false;
                block = null;
                String invalid = firstForbidden(blockCode, ";,[]'\"");
                if (invalid != null) {
                    errors.add(new ImportError(file, line.number(),
                            "The course code '" + blockCode + "' contains the character " + invalid));
                } else if (!currentCourses.containsKey(blockCode)) {
                    errors.add(new ImportError(file, line.number(),
                            "Unknown course '" + blockCode + "' (import the list of courses first)"));
                } else if (firstLine.putIfAbsent(blockCode, line.number()) != null) {
                    errors.add(new ImportError(file, line.number(),
                            "The course '" + blockCode + "' has two blocks (first on line " + firstLine.get(blockCode) + ")"));
                } else {
                    block = copyOf(currentCourses.get(blockCode));
                    data.add(block);
                    after.put(blockCode, new LinkedHashSet<>());
                }
                continue;
            }

            if (blockCode == null || blockHasList) {
                errors.add(new ImportError(file, line.number(),
                        "A list of students must come directly after a course code"));
                continue;
            }
            blockHasList = true;
            List<String> ids = studentList(file, line, errors);
            if (ids == null) {
                continue;
            }
            List<String> unknown = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            Set<String> repeated = new LinkedHashSet<>();
            for (String id : ids) {
                if (!seen.add(id)) {
                    repeated.add(id);
                } else if (!knownStudents.contains(id)) {
                    unknown.add(id);
                } else if (block != null) {
                    block.addStudent(students.computeIfAbsent(id, Student::new));
                    after.get(blockCode).add(id);
                }
            }
            if (!unknown.isEmpty()) {
                errors.add(new ImportError(file, line.number(), "Unknown student ID(s): " + named(unknown)
                        + " (import the list of students first)"));
            }
            if (!repeated.isEmpty()) {
                errors.add(new ImportError(file, line.number(),
                        "Student ID(s) listed more than once for this course: " + named(new ArrayList<>(repeated))));
            }
        }
        if (blockCode != null && !blockHasList) {
            errors.add(new ImportError(file, blockLine, "The course '" + blockCode + "' has no list of students"));
        }

        int added = 0;
        int changed = 0;
        for (Map.Entry<String, Set<String>> entry : after.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            Set<String> old = before.get(entry.getKey());
            if (old == null) {
                added++;
            } else if (!old.equals(entry.getValue())) {
                changed++;
            }
        }
        int removed = 0;
        for (String code : before.keySet()) {
            Set<String> now = after.get(code);
            if (now == null || now.isEmpty()) {
                removed++;
            }
        }
        return new Parsed(data, new ChangeSummary(added, changed, removed));
    }

    // ------------------------------------------------------------------ checking one line

    /**
     * Reads files with one value per line (courses, students, invigilators). Returns the valid values in the order
     * of the file, without the repeated ones, and adds a problem for every invalid line.
     */
    private List<String> singleValues(String file, List<Line> lines, String what, String forbidden,
                                      List<ImportError> errors) {
        Map<String, Integer> firstLine = new LinkedHashMap<>();
        for (Line line : lines) {
            String invalid = firstForbidden(line.text(), forbidden);
            if (invalid != null) {
                errors.add(new ImportError(file, line.number(), "The " + what + " '" + line.text()
                        + "' contains the character " + invalid + ". A line must have only one " + what));
            } else if (firstLine.putIfAbsent(line.text(), line.number()) != null) {
                errors.add(new ImportError(file, line.number(), "The " + what + " '" + line.text()
                        + "' is listed twice (first on line " + firstLine.get(line.text()) + ")"));
            }
        }
        return new ArrayList<>(firstLine.keySet());
    }

    /** Splits "left;right" into two cleaned texts, or returns null if there is not exactly one semicolon. */
    private static String[] splitPair(String text) {
        String[] parts = text.split(";", -1);
        return parts.length == 2 ? new String[] {clean(parts[0]), clean(parts[1])} : null;
    }

    /** Reads a whole number greater than 0, or adds a problem and returns null. */
    private static Integer wholeNumber(String file, int row, String what, String text, List<ImportError> errors) {
        int value;
        try {
            value = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            errors.add(new ImportError(file, row, "The " + what + " '" + text + "' is not a whole number"));
            return null;
        }
        if (value <= 0) {
            errors.add(new ImportError(file, row, "The " + what + " must be greater than 0, but it is " + value));
            return null;
        }
        return value;
    }

    /**
     * Reads a list of students like ['Std_ID_170', 'Std_ID_077']. Quotes are optional. Returns null (and adds a
     * problem) if the line is not a list in square brackets.
     */
    private static List<String> studentList(String file, Line line, List<ImportError> errors) {
        String text = line.text();
        if (!text.endsWith("]")) {
            errors.add(new ImportError(file, line.number(),
                    "The list of students must end with ']', for example ['Std_ID_001', 'Std_ID_002']"));
            return null;
        }
        String inner = text.substring(1, text.length() - 1);
        List<String> ids = new ArrayList<>();
        if (inner.isBlank()) {
            return ids;
        }
        String[] items = inner.split(",", -1);
        for (int i = 0; i < items.length; i++) {
            String item = clean(items[i]);
            if (item.length() >= 2 && (item.charAt(0) == '\'' || item.charAt(0) == '"')
                    && item.charAt(item.length() - 1) == item.charAt(0)) {
                item = clean(item.substring(1, item.length() - 1));
            }
            if (item.isEmpty()) {
                // One comma at the end of the list is allowed, as in Python lists.
                if (i == items.length - 1 && i > 0) {
                    continue;
                }
                errors.add(new ImportError(file, line.number(), "The list of students has an empty student ID"));
                return null;
            }
            if (item.indexOf('\'') >= 0 || item.indexOf('"') >= 0 || item.indexOf('[') >= 0 || item.indexOf(']') >= 0) {
                errors.add(new ImportError(file, line.number(), "The student ID '" + item
                        + "' has a wrong quote or bracket. Write the IDs like 'Std_ID_001', separated by commas"));
                return null;
            }
            ids.add(item);
        }
        return ids;
    }

    /** The first character of the text that is in the list of forbidden characters, written with quotes, or null. */
    private static String firstForbidden(String text, String forbidden) {
        for (char c : text.toCharArray()) {
            if (forbidden.indexOf(c) >= 0) {
                return "'" + c + "'";
            }
        }
        return null;
    }

    private static String named(List<String> ids) {
        if (ids.size() <= MAX_NAMED_IDS) {
            return String.join(", ", ids);
        }
        return String.join(", ", ids.subList(0, MAX_NAMED_IDS)) + " and " + (ids.size() - MAX_NAMED_IDS) + " more";
    }

    // ------------------------------------------------------------------ the saved data

    private Map<String, Course> coursesByCode() {
        Map<String, Course> courses = new LinkedHashMap<>();
        for (Object o : repository.loadCurrentData(FileType.COURSES)) {
            Course course = (Course) o;
            courses.put(course.getCode(), course);
        }
        return courses;
    }

    private Set<String> studentIds() {
        Set<String> ids = new HashSet<>();
        for (Object o : repository.loadCurrentData(FileType.STUDENTS)) {
            ids.add(((Student) o).getId());
        }
        return ids;
    }

    private int defaultExamDuration() {
        ExamPeriod period = repository.loadExamPeriod();
        return period == null ? DEFAULT_EXAM_DURATION : period.getDefaultExamDuration();
    }

    /** A course with the same data but without students, so the new students of the attendance file can be added. */
    private static Course copyOf(Course course) {
        Course copy = new Course(course.getCode(), course.getExamDuration());
        copy.setDifficultyLevel(course.getDifficultyLevel());
        course.getRequiredFeatures().forEach(copy::addRequiredFeature);
        copy.setFixedTimeSlot(course.getFixedTimeSlot());
        return copy;
    }

    /** Counts the records that are new, and the saved ones that are not in the file. */
    private static ChangeSummary compareKeys(Set<String> inFile, Set<String> saved) {
        int added = (int) inFile.stream().filter(k -> !saved.contains(k)).count();
        int removed = (int) saved.stream().filter(k -> !inFile.contains(k)).count();
        return new ChangeSummary(added, 0, removed);
    }
}
