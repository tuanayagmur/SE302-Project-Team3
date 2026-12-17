package edu.ieu.se302.examscheduler.logic;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import edu.ieu.se302.examscheduler.model.ClassroomAllocation;
import edu.ieu.se302.examscheduler.model.ExamSchedule;
import edu.ieu.se302.examscheduler.model.Invigilator;
import edu.ieu.se302.examscheduler.model.ScheduledExam;
import edu.ieu.se302.examscheduler.model.Student;

/**
 * Saves the schedule as a PDF file (FR 21): a title block, then one table per exam day with the time,
 * course, number of students, classrooms and invigilators of each exam. Long cells wrap, the table head
 * is repeated on every page and every page has a footer with its number.
 */
public class PdfExporter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter CREATED = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final PDRectangle PAGE = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float MARGIN = 40;
    private static final float BOTTOM = 50;
    private static final float FONT_SIZE = 9.5f;
    private static final float LEADING = 12.5f;
    private static final float PAD = 6;

    private static final Color INK = new Color(0x22, 0x2B, 0x38);
    private static final Color MUTED = new Color(0x6B, 0x75, 0x82);
    private static final Color ACCENT = new Color(0x1F, 0x4E, 0x79);
    private static final Color HEAD_FILL = new Color(0xE9, 0xEE, 0xF4);
    private static final Color STRIPE = new Color(0xF7, 0xF8, 0xFA);
    private static final Color RULE = new Color(0xD5, 0xDA, 0xE1);

    private static final String[] HEADERS = {"Time", "Slot", "Course", "Students", "Classrooms", "Invigilators"};
    private static final float[] WIDTHS = {80, 40, 130, 60, 200, 251}; // the page width minus the margins

    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    private PDDocument document;
    private PDPageContentStream out;
    private float y;

    public void exportToPdf(ExamSchedule schedule, File file) {
        if (schedule == null) {
            throw new IllegalArgumentException("Schedule cannot be null");
        }
        List<ScheduledExam> exams = new ArrayList<>(schedule.getExams());
        exams.removeIf(e -> e.getTimeSlot() == null);
        exams.sort(Comparator.comparing((ScheduledExam e) -> e.getTimeSlot().getDate())
                .thenComparingInt(e -> e.getTimeSlot().getSlotNumber())
                .thenComparing(e -> e.getCourse().getCode()));
        Map<LocalDate, List<ScheduledExam>> byDay = new LinkedHashMap<>();
        for (ScheduledExam exam : exams) {
            byDay.computeIfAbsent(exam.getTimeSlot().getDate(), d -> new ArrayList<>()).add(exam);
        }

        try (PDDocument doc = new PDDocument()) {
            document = doc;
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("Exam Schedule");
            info.setCreator("Exam Scheduler");

            newPage();
            titleBlock(schedule, exams, byDay);
            if (!exams.isEmpty()) {
                tableHead();
            }
            for (Map.Entry<LocalDate, List<ScheduledExam>> day : byDay.entrySet()) {
                dayTable(day.getKey(), day.getValue());
            }
            if (exams.isEmpty()) {
                text("The schedule has no exams.", MARGIN, y - FONT_SIZE, REGULAR, 11, MUTED);
            }
            out.close();
            footers();
            doc.save(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            document = null;
            out = null;
        }
    }

    // ------------------------------------------------------------------ layout

    private void titleBlock(ExamSchedule schedule, List<ScheduledExam> exams, Map<LocalDate, List<ScheduledExam>> byDay)
            throws IOException {
        text("Exam Schedule", MARGIN, y - 22, BOLD, 22, INK);
        y -= 36;
        List<LocalDate> days = new ArrayList<>(byDay.keySet());
        Set<Student> students = new HashSet<>();
        int rooms = 0;
        for (ScheduledExam exam : exams) {
            students.addAll(exam.getStudents());
            rooms += exam.getAllocations().size();
        }
        String summary = (days.isEmpty() ? "" : days.get(0).format(SHORT) + " - "
                + days.get(days.size() - 1).format(SHORT) + "     ")
                + exams.size() + " exams on " + days.size() + " days     "
                + students.size() + " students     " + rooms + " classroom bookings";
        text(summary, MARGIN, y - 11, REGULAR, 11, MUTED);
        y -= 17;
        LocalDateTime created = schedule.getCreatedAt() == null ? LocalDateTime.now() : schedule.getCreatedAt();
        text("Created " + created.format(CREATED), MARGIN, y - 9, REGULAR, 9, MUTED);
        y -= 18;
        rule(MARGIN, y, PAGE.getWidth() - MARGIN, ACCENT, 1.5f);
        y -= 20;
    }

    /** One day of the table: a band with the day, then one row per exam. */
    private void dayTable(LocalDate day, List<ScheduledExam> exams) throws IOException {
        List<String[]> rows = new ArrayList<>();
        for (ScheduledExam exam : exams) {
            rows.add(row(exam));
        }
        // the day band and its first exam stay on one page; a new page repeats the table head
        if (y - (DAY_BAND + rowHeight(rows.get(0))) < BOTTOM) {
            newPage();
            tableHead();
        }
        dayBand(day, exams.size(), false);
        for (int i = 0; i < rows.size(); i++) {
            float h = rowHeight(rows.get(i));
            if (y - h < BOTTOM) {
                newPage();
                tableHead();
                dayBand(day, exams.size(), true);
            }
            tableRow(rows.get(i), h, i % 2 == 1);
        }
    }

    private static final float DAY_BAND = 22;

    private void dayBand(LocalDate day, int count, boolean continued) throws IOException {
        y -= 6;
        fill(MARGIN, y - DAY_BAND, 3, DAY_BAND, ACCENT);
        text(day.format(DAY) + (continued ? " (continued)" : ""), MARGIN + 10, y - 15, BOLD, 10.5f, INK);
        String exams = count + (count == 1 ? " exam" : " exams");
        text(exams, MARGIN + tableWidth() - PAD - width(exams, REGULAR, 8.5f), y - 15, REGULAR, 8.5f, MUTED);
        y -= DAY_BAND;
        rule(MARGIN, y, MARGIN + tableWidth(), RULE, 0.5f);
    }

    private static float headHeight() {
        return 22;
    }

    private void tableHead() throws IOException {
        float h = headHeight();
        fill(MARGIN, y - h, tableWidth(), h, HEAD_FILL);
        float x = MARGIN;
        for (int c = 0; c < HEADERS.length; c++) {
            text(HEADERS[c].toUpperCase(Locale.ENGLISH), x + PAD, y - 14.5f, BOLD, 7.5f, ACCENT);
            x += WIDTHS[c];
        }
        y -= h;
    }

    private void tableRow(String[] cells, float h, boolean striped) throws IOException {
        if (striped) {
            fill(MARGIN, y - h, tableWidth(), h, STRIPE);
        }
        float x = MARGIN;
        for (int c = 0; c < cells.length; c++) {
            PDType1Font font = c == 2 ? BOLD : REGULAR;
            float baseline = y - PAD - FONT_SIZE + 1.5f;
            for (String line : wrap(cells[c], font, WIDTHS[c] - 2 * PAD)) {
                text(line, x + PAD, baseline, font, FONT_SIZE, c == 1 ? MUTED : INK);
                baseline -= LEADING;
            }
            x += WIDTHS[c];
        }
        y -= h;
        rule(MARGIN, y, MARGIN + tableWidth(), RULE, 0.5f);
    }

    private static float rowHeight(String[] cells) throws IOException {
        int lines = 1;
        for (int c = 0; c < cells.length; c++) {
            lines = Math.max(lines, wrap(cells[c], c == 2 ? BOLD : REGULAR, WIDTHS[c] - 2 * PAD).size());
        }
        return lines * LEADING + 2 * PAD - 1;
    }

    static String[] row(ScheduledExam exam) {
        List<String> rooms = new ArrayList<>();
        Set<String> people = new LinkedHashSet<>();
        for (ClassroomAllocation a : exam.getAllocations()) {
            String room = a.getClassroom().getName();
            if (exam.getAllocations().size() > 1) {
                room += " (" + a.getStudentCount() + ")";
            }
            rooms.add(room);
            for (Invigilator invigilator : a.getInvigilators()) {
                people.add(invigilator.getName());
            }
        }
        return new String[] {
            exam.getStartTime().format(TIME) + " - " + exam.getEndTime().format(TIME),
            String.valueOf(exam.getTimeSlot().getSlotNumber()),
            exam.getCourse().getCode(),
            String.valueOf(exam.getStudents().size()),
            rooms.isEmpty() ? "-" : String.join(", ", rooms),
            people.isEmpty() ? "-" : String.join(", ", people)
        };
    }

    private void footers() throws IOException {
        int total = document.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream footer = new PDPageContentStream(document, document.getPage(i),
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                out = footer;
                rule(MARGIN, 34, PAGE.getWidth() - MARGIN, RULE, 0.5f);
                text("Exam Scheduler", MARGIN, 22, REGULAR, 8, MUTED);
                String number = "Page " + (i + 1) + " of " + total;
                text(number, PAGE.getWidth() - MARGIN - width(number, REGULAR, 8), 22, REGULAR, 8, MUTED);
            }
        }
    }

    // ------------------------------------------------------------------ drawing helpers

    private void newPage() throws IOException {
        if (out != null) {
            out.close();
        }
        PDPage page = new PDPage(PAGE);
        document.addPage(page);
        out = new PDPageContentStream(document, page);
        y = PAGE.getHeight() - MARGIN;
    }

    private static float tableWidth() {
        float sum = 0;
        for (float w : WIDTHS) {
            sum += w;
        }
        return sum;
    }

    private void text(String s, float x, float baseline, PDType1Font font, float size, Color color) throws IOException {
        out.beginText();
        out.setNonStrokingColor(color);
        out.setFont(font, size);
        out.newLineAtOffset(x, baseline);
        out.showText(clean(s));
        out.endText();
    }

    private void fill(float x, float yBottom, float w, float h, Color color) throws IOException {
        out.setNonStrokingColor(color);
        out.addRect(x, yBottom, w, h);
        out.fill();
    }

    private void rule(float x1, float yy, float x2, Color color, float lineWidth) throws IOException {
        out.setStrokingColor(color);
        out.setLineWidth(lineWidth);
        out.moveTo(x1, yy);
        out.lineTo(x2, yy);
        out.stroke();
    }

    private static float width(String s, PDType1Font font, float size) throws IOException {
        return font.getStringWidth(clean(s)) / 1000 * size;
    }

    /** Splits a cell into lines that fit the column; a word that is longer than the column is cut. */
    static List<String> wrap(String s, PDType1Font font, float max) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : clean(s).split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (width(candidate, font, FONT_SIZE) <= max) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            while (width(word, font, FONT_SIZE) > max && word.length() > 1) {
                int cut = word.length() - 1;
                while (cut > 1 && width(word.substring(0, cut), font, FONT_SIZE) > max) {
                    cut--;
                }
                lines.add(word.substring(0, cut));
                word = word.substring(cut);
            }
            line.append(word);
        }
        if (line.length() > 0 || lines.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    /**
     * The standard PDF fonts have no ğ, ş, ı or İ, so these letters are written without their marks;
     * ö, ü, ç and the other Latin-1 letters are kept, and any other character becomes '?'.
     */
    static String clean(String text) {
        String s = text.replace('ğ', 'g').replace('Ğ', 'G')
                .replace('ş', 's').replace('Ş', 'S')
                .replace('ı', 'i').replace('İ', 'I')
                .replace('–', '-').replace('—', '-');
        StringBuilder result = new StringBuilder();
        for (char ch : s.toCharArray()) {
            boolean ascii = ch >= 0x20 && ch <= 0x7E;
            boolean latin1 = ch >= 0xA0 && ch <= 0xFF;
            result.append(ascii || latin1 ? ch : '?');
        }
        return result.toString();
    }
}
