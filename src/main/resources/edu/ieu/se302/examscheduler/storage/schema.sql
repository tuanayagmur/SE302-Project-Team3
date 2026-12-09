-- Exam Scheduler database (Section 7 of the design document, docs/design/umut/Database.png)
-- Dates are stored as text yyyy-MM-dd, times as HH:mm and date-times as yyyy-MM-ddTHH:mm:ss.
-- Every statement ends with a semicolon at the end of a line, and comments do not contain one.
-- When a parent row is deleted, the rows that belong to it are deleted too (ON DELETE CASCADE).
-- A course that is fixed to a time slot loses this fixing if the slot is removed (ON DELETE SET NULL).

CREATE TABLE IF NOT EXISTS exam_period (
    period_id                 INTEGER PRIMARY KEY,
    start_date                TEXT    NOT NULL,
    end_date                  TEXT    NOT NULL,
    default_exam_duration     INTEGER NOT NULL CHECK (default_exam_duration > 0),
    changeover_minutes        INTEGER NOT NULL CHECK (changeover_minutes > 0),
    students_per_invigilator  INTEGER NOT NULL CHECK (students_per_invigilator > 0),
    invigilator_break_minutes INTEGER NOT NULL CHECK (invigilator_break_minutes > 0),
    max_duties_per_day        INTEGER NOT NULL CHECK (max_duties_per_day > 0)
);

CREATE TABLE IF NOT EXISTS excluded_day (
    period_id     INTEGER NOT NULL REFERENCES exam_period (period_id) ON DELETE CASCADE,
    excluded_date TEXT    NOT NULL,
    PRIMARY KEY (period_id, excluded_date)
);

CREATE TABLE IF NOT EXISTS time_slot (
    slot_id     INTEGER PRIMARY KEY,
    period_id   INTEGER NOT NULL REFERENCES exam_period (period_id) ON DELETE CASCADE,
    exam_date   TEXT    NOT NULL,
    slot_number INTEGER NOT NULL,
    start_time  TEXT    NOT NULL,
    end_time    TEXT    NOT NULL,
    UNIQUE (period_id, exam_date, slot_number)
);

CREATE TABLE IF NOT EXISTS student (
    student_id TEXT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS course (
    course_code      TEXT    PRIMARY KEY,
    exam_duration    INTEGER NOT NULL CHECK (exam_duration > 0),
    difficulty_level INTEGER NOT NULL DEFAULT 1 CHECK (difficulty_level BETWEEN 1 AND 3),
    fixed_slot_id    INTEGER REFERENCES time_slot (slot_id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS course_required_feature (
    course_code  TEXT NOT NULL REFERENCES course (course_code) ON DELETE CASCADE,
    feature_name TEXT NOT NULL,
    PRIMARY KEY (course_code, feature_name)
);

CREATE TABLE IF NOT EXISTS enrollment (
    course_code TEXT NOT NULL REFERENCES course (course_code) ON DELETE CASCADE,
    student_id  TEXT NOT NULL REFERENCES student (student_id) ON DELETE CASCADE,
    PRIMARY KEY (course_code, student_id)
);

CREATE TABLE IF NOT EXISTS classroom (
    classroom_id INTEGER PRIMARY KEY,
    name         TEXT    NOT NULL UNIQUE,
    capacity     INTEGER NOT NULL CHECK (capacity > 0)
);

CREATE TABLE IF NOT EXISTS classroom_feature (
    classroom_id INTEGER NOT NULL REFERENCES classroom (classroom_id) ON DELETE CASCADE,
    feature_name TEXT    NOT NULL,
    PRIMARY KEY (classroom_id, feature_name)
);

CREATE TABLE IF NOT EXISTS classroom_unavailability (
    classroom_id INTEGER NOT NULL REFERENCES classroom (classroom_id) ON DELETE CASCADE,
    slot_id      INTEGER NOT NULL REFERENCES time_slot (slot_id) ON DELETE CASCADE,
    PRIMARY KEY (classroom_id, slot_id)
);

CREATE TABLE IF NOT EXISTS invigilator (
    invigilator_id INTEGER PRIMARY KEY,
    name           TEXT    NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS invigilator_unavailability (
    invigilator_id INTEGER NOT NULL REFERENCES invigilator (invigilator_id) ON DELETE CASCADE,
    slot_id        INTEGER NOT NULL REFERENCES time_slot (slot_id) ON DELETE CASCADE,
    PRIMARY KEY (invigilator_id, slot_id)
);

CREATE TABLE IF NOT EXISTS exam_schedule (
    schedule_id INTEGER PRIMARY KEY,
    period_id   INTEGER NOT NULL REFERENCES exam_period (period_id) ON DELETE CASCADE,
    status      TEXT    NOT NULL CHECK (status IN ('VALID', 'OUTDATED')),
    created_at  TEXT    NOT NULL
);

CREATE TABLE IF NOT EXISTS scheduled_exam (
    scheduled_exam_id INTEGER PRIMARY KEY,
    schedule_id       INTEGER NOT NULL REFERENCES exam_schedule (schedule_id) ON DELETE CASCADE,
    course_code       TEXT    NOT NULL REFERENCES course (course_code) ON DELETE CASCADE,
    slot_id           INTEGER NOT NULL REFERENCES time_slot (slot_id) ON DELETE CASCADE,
    UNIQUE (schedule_id, course_code)
);

CREATE TABLE IF NOT EXISTS classroom_allocation (
    allocation_id     INTEGER PRIMARY KEY,
    scheduled_exam_id INTEGER NOT NULL REFERENCES scheduled_exam (scheduled_exam_id) ON DELETE CASCADE,
    classroom_id      INTEGER NOT NULL REFERENCES classroom (classroom_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS allocation_student (
    allocation_id INTEGER NOT NULL REFERENCES classroom_allocation (allocation_id) ON DELETE CASCADE,
    student_id    TEXT    NOT NULL REFERENCES student (student_id) ON DELETE CASCADE,
    PRIMARY KEY (allocation_id, student_id)
);

CREATE TABLE IF NOT EXISTS allocation_invigilator (
    allocation_id  INTEGER NOT NULL REFERENCES classroom_allocation (allocation_id) ON DELETE CASCADE,
    invigilator_id INTEGER NOT NULL REFERENCES invigilator (invigilator_id) ON DELETE CASCADE,
    PRIMARY KEY (allocation_id, invigilator_id)
);
