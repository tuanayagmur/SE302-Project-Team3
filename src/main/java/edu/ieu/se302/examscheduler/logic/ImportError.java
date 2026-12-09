package edu.ieu.se302.examscheduler.logic;

/**
 * One problem that was found in an input file (FR 24).
 *
 * @param file   the name of the file
 * @param row    the line number in the file, counted from 1 (the title line is line 1); 0 if the problem is
 *               about the whole file, for example "file not found"
 * @param reason the cause of the problem, in simple English
 */
public record ImportError(String file, int row, String reason) {

    /** For example: {@code classrooms.txt, line 4: capacity 'abc' is not a whole number}. */
    @Override
    public String toString() {
        return row > 0 ? file + ", line " + row + ": " + reason : file + ": " + reason;
    }
}
