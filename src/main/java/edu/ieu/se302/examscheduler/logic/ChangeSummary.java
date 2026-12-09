package edu.ieu.se302.examscheduler.logic;

/**
 * How many records an import will add, change and remove. It is shown to the user before the data is
 * saved (FR 25).
 */
public record ChangeSummary(int added, int changed, int removed) {

    @Override
    public String toString() {
        return added + " added, " + changed + " changed, " + removed + " removed";
    }
}
