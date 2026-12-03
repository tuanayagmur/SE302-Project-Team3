# Invigilator Management Design Notes (T5)

## Flow & Method Contracts
* `ScheduleController` triggers `assign(schedule)` on `InvigilatorAssigner` from the `Student Affairs` flow.
* `InvigilatorAssigner` fetches data via `loadExamPeriod()` and `loadCurrentData(INVIGILATORS)` from `DataRepository`.
* Per `ScheduledExam` and `ClassroomAllocation`, required count is derived from `getStudentCount()`, eligibility is checked via `canSupervise(inv, exam)` (delegating availability to `inv.isAvailable(slot)`), and assignments are applied with `setInvigilators(selected)`.
* Updated state is persisted with `saveSchedule(schedule)` on `DataRepository`, returning `List<String>` (messages/warnings or empty/skipped list when no invigilators exist).

## Revisions Applied
* Replaced `Staff` / `UserInterface` and `assignInvigilators(scheduleId)` with `Student Affairs`, `ScheduleController`, and `assign(schedule)`.
* Consolidated availability/conflict/daily-duty checks under `canSupervise(inv, exam)` and removed `clearAssignments` plus hardcoded period settings.
* Changed return contract to `List<String>` instead of `AssignmentReport` and aligned exporter/assignment notes with `Invigilator`, `InvigilatorAssigner`, and `ScheduleExporter`.
