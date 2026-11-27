using Myonic.Core.Formatting;
using Myonic.Core.Models;
using Myonic.Core.Repositories;

namespace Myonic.Data.Repositories;

public sealed class WorkoutScheduleRepository : IWorkoutScheduleRepository
{
    private readonly MyonicDatabase _database;

    public WorkoutScheduleRepository(MyonicDatabase database) => _database = database;

    public async Task<IReadOnlyList<PlannedWorkoutSummary>> GetPlannedWorkoutsForDateAsync(DateTime date)
    {
        await EnsureScheduledWorkoutsForRangeAsync(date, date);

        var db = await _database.GetConnectionAsync();
        var targetDate = date.Date;
        var dayOfWeek = date.DayOfWeek;

        // 1. Explicitly scheduled workouts on this date (excluding cancelled)
        var scheduledEntries = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.Date == targetDate && sw.Status != ScheduledWorkoutStatus.Cancelled)
            .ToListAsync();

        var scheduledMap = scheduledEntries
            .GroupBy(sw => sw.ProgramWorkoutId)
            .ToDictionary(g => g.Key, g => g.First());

        // 2. Program workouts matching DefaultDayOfWeek (only from non-archived programs)
        var defaultDayWorkouts = await db.QueryAsync<ProgramWorkout>(
            """
            SELECT pw.* FROM ProgramWorkout pw
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE pw.DefaultDayOfWeek = ? AND p.IsArchived = 0
            """, (int)dayOfWeek);

        // Exclude workouts rescheduled away from targetDate or cancelled on targetDate
        var movedAwayIds = (await db.Table<ScheduledWorkout>()
            .Where(sw => sw.OriginalDate == targetDate && sw.Date != targetDate)
            .ToListAsync())
            .Select(sw => sw.ProgramWorkoutId)
            .ToHashSet();

        var cancelledIds = (await db.Table<ScheduledWorkout>()
            .Where(sw => sw.Date == targetDate && sw.Status == ScheduledWorkoutStatus.Cancelled)
            .ToListAsync())
            .Select(sw => sw.ProgramWorkoutId)
            .ToHashSet();

        var matchedWorkoutIds = new HashSet<int>(scheduledMap.Keys);
        foreach (var dw in defaultDayWorkouts)
        {
            if (!movedAwayIds.Contains(dw.Id) && !cancelledIds.Contains(dw.Id))
            {
                matchedWorkoutIds.Add(dw.Id);
            }
        }

        var summaries = await BuildSummariesAsync(db, matchedWorkoutIds);
        var result = new List<PlannedWorkoutSummary>(summaries.Count);
        foreach (var workoutId in matchedWorkoutIds)
        {
            if (summaries.TryGetValue(workoutId, out var summary))
            {
                summary.ScheduledDate = targetDate;
                if (scheduledMap.TryGetValue(workoutId, out var sw))
                {
                    summary.ScheduledWorkoutId = sw.Id;
                    summary.OriginalDate = sw.OriginalDate;
                    summary.Status = sw.Status;
                }
                else
                {
                    summary.OriginalDate = targetDate;
                }
                result.Add(summary);
            }
        }

        return result;
    }

    public async Task<IReadOnlyList<PlannedWorkoutSummary>> GetAllAvailableProgramWorkoutsAsync()
    {
        var db = await _database.GetConnectionAsync();
        var workouts = await db.QueryAsync<ProgramWorkout>(
            """
            SELECT pw.* FROM ProgramWorkout pw
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE p.IsArchived = 0
            ORDER BY pw.ProgramId, pw."Order"
            """);

        var summaries = await BuildSummariesAsync(db, workouts.Select(w => w.Id));
        var result = new List<PlannedWorkoutSummary>(workouts.Count);
        foreach (var w in workouts)
        {
            if (summaries.TryGetValue(w.Id, out var summary))
                result.Add(summary);
        }

        return result;
    }

    public async Task<(IReadOnlySet<DayOfWeek> DefaultDays, IReadOnlySet<DateTime> ScheduledDates)> GetPlannedDayIndicatorsForWeekAsync(DateTime fromDate, DateTime toDate)
    {
        await EnsureScheduledWorkoutsForRangeAsync(fromDate, toDate);

        var db = await _database.GetConnectionAsync();

        var defaultDaysRaw = await db.ExecuteScalarAsync<string>(
            """
            SELECT GROUP_CONCAT(DISTINCT pw.DefaultDayOfWeek)
            FROM ProgramWorkout pw
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE pw.DefaultDayOfWeek IS NOT NULL AND p.IsArchived = 0
            """);

        var defaultDays = new HashSet<DayOfWeek>();
        if (!string.IsNullOrEmpty(defaultDaysRaw))
        {
            foreach (var part in defaultDaysRaw.Split(','))
            {
                if (int.TryParse(part, out var val))
                    defaultDays.Add((DayOfWeek)val);
            }
        }

        var scheduled = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.Date >= fromDate.Date && sw.Date <= toDate.Date && sw.Status != ScheduledWorkoutStatus.Cancelled)
            .ToListAsync();

        var scheduledDates = new HashSet<DateTime>(scheduled.Select(s => s.Date.Date));

        return (defaultDays, scheduledDates);
    }

    public async Task<(IReadOnlySet<DateTime> MovedAwayDates, IReadOnlySet<DateTime> CancelledDates)> GetScheduleOverridesForRangeAsync(DateTime fromDate, DateTime toDate)
    {
        var db = await _database.GetConnectionAsync();
        var start = fromDate.Date;
        var end = toDate.Date;

        var movedAway = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.OriginalDate >= start && sw.OriginalDate <= end && sw.Date != sw.OriginalDate)
            .ToListAsync();

        var cancelled = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.Date >= start && sw.Date <= end && sw.Status == ScheduledWorkoutStatus.Cancelled)
            .ToListAsync();

        var movedAwayDates = new HashSet<DateTime>(movedAway.Where(m => m.OriginalDate.HasValue).Select(m => m.OriginalDate!.Value.Date));
        var cancelledDates = new HashSet<DateTime>(cancelled.Select(c => c.Date.Date));

        return (movedAwayDates, cancelledDates);
    }

    public async Task<IReadOnlySet<DateTime>> GetActiveScheduledDatesForRangeAsync(DateTime fromDate, DateTime toDate)
    {
        await EnsureScheduledWorkoutsForRangeAsync(fromDate, toDate);

        var db = await _database.GetConnectionAsync();
        var start = fromDate.Date;
        var end = toDate.Date;
        if (start > end) (start, end) = (end, start);

        var planned = await db.QueryAsync<ScheduledWorkout>(
            """
            SELECT sw.* FROM ScheduledWorkout sw
            INNER JOIN ProgramWorkout pw ON pw.Id = sw.ProgramWorkoutId
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE sw.Date >= ? AND sw.Date <= ?
              AND sw.Status = ?
              AND p.IsArchived = 0
            """,
            start, end, (int)ScheduledWorkoutStatus.Planned);

        return planned.Select(s => s.Date.Date).ToHashSet();
    }

    public async Task<ScheduledWorkout> RescheduleWorkoutAsync(int programWorkoutId, DateTime originalDate, DateTime newDate)
    {
        var db = await _database.GetConnectionAsync();
        var orig = originalDate.Date;
        var target = newDate.Date;

        // Try to find an existing ScheduledWorkout record for this workout on original date or already rescheduled
        var existing = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.ProgramWorkoutId == programWorkoutId && (sw.Date == orig || sw.OriginalDate == orig))
            .FirstOrDefaultAsync();

        if (existing != null)
        {
            existing.OriginalDate ??= orig;
            existing.Date = target;
            existing.Status = ScheduledWorkoutStatus.Planned;
            await db.UpdateAsync(existing);
            return existing;
        }

        var newEntry = new ScheduledWorkout
        {
            ProgramWorkoutId = programWorkoutId,
            OriginalDate = orig,
            Date = target,
            Status = ScheduledWorkoutStatus.Planned
        };
        await db.InsertAsync(newEntry);
        return newEntry;
    }

    public async Task<ScheduledWorkout> ScheduleWorkoutAsync(int programWorkoutId, DateTime targetDate)
    {
        var db = await _database.GetConnectionAsync();
        var target = targetDate.Date;

        var existing = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.ProgramWorkoutId == programWorkoutId && sw.Date == target)
            .FirstOrDefaultAsync();

        if (existing != null)
        {
            existing.Status = ScheduledWorkoutStatus.Planned;
            await db.UpdateAsync(existing);
            return existing;
        }

        var entry = new ScheduledWorkout
        {
            ProgramWorkoutId = programWorkoutId,
            Date = target,
            OriginalDate = target,
            Status = ScheduledWorkoutStatus.Planned
        };
        await db.InsertAsync(entry);
        return entry;
    }

    public async Task CancelScheduledWorkoutAsync(int programWorkoutId, DateTime date)
    {
        var db = await _database.GetConnectionAsync();
        var target = date.Date;

        var existing = await db.Table<ScheduledWorkout>()
            .Where(sw => sw.ProgramWorkoutId == programWorkoutId && (sw.Date == target || sw.OriginalDate == target))
            .FirstOrDefaultAsync();

        if (existing != null)
        {
            existing.Status = ScheduledWorkoutStatus.Cancelled;
            await db.UpdateAsync(existing);
        }
        else
        {
            var cancelled = new ScheduledWorkout
            {
                ProgramWorkoutId = programWorkoutId,
                Date = target,
                OriginalDate = target,
                Status = ScheduledWorkoutStatus.Cancelled
            };
            await db.InsertAsync(cancelled);
        }
    }

    public async Task EnsureScheduledWorkoutsForRangeAsync(DateTime fromDate, DateTime toDate)
    {
        var db = await _database.GetConnectionAsync();
        var start = fromDate.Date;
        var end = toDate.Date;
        if (start > end) (start, end) = (end, start);

        // Active programs and their workouts with DefaultDayOfWeek
        var defaultDayWorkouts = await db.QueryAsync<ProgramWorkout>(
            """
            SELECT pw.* FROM ProgramWorkout pw
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE pw.DefaultDayOfWeek IS NOT NULL AND p.IsArchived = 0
            """);

        if (defaultDayWorkouts.Count == 0) return;

        // Existing scheduled workouts in the range (either Date in range or OriginalDate in range)
        var existingSchedules = await db.Table<ScheduledWorkout>()
            .Where(sw => (sw.Date >= start && sw.Date <= end) || (sw.OriginalDate >= start && sw.OriginalDate <= end))
            .ToListAsync();

        var existingKeySet = new HashSet<(int ProgramWorkoutId, DateTime Date)>();
        foreach (var s in existingSchedules)
        {
            existingKeySet.Add((s.ProgramWorkoutId, s.Date.Date));
            if (s.OriginalDate.HasValue)
            {
                existingKeySet.Add((s.ProgramWorkoutId, s.OriginalDate.Value.Date));
            }
        }

        var toInsert = new List<ScheduledWorkout>();
        for (var d = start; d <= end; d = d.AddDays(1))
        {
            var dow = (int)d.DayOfWeek;
            foreach (var pw in defaultDayWorkouts)
            {
                if ((int?)pw.DefaultDayOfWeek == dow)
                {
                    if (!existingKeySet.Contains((pw.Id, d)))
                    {
                        toInsert.Add(new ScheduledWorkout
                        {
                            ProgramWorkoutId = pw.Id,
                            Date = d,
                            OriginalDate = d,
                            Status = ScheduledWorkoutStatus.Planned
                        });
                        existingKeySet.Add((pw.Id, d));
                    }
                }
            }
        }

        if (toInsert.Count > 0)
        {
            await db.InsertAllAsync(toInsert);
        }
    }

    public async Task<ScheduledWorkout?> GetScheduledWorkoutForDateAsync(int programWorkoutId, DateTime date)
    {
        var db = await _database.GetConnectionAsync();
        var target = date.Date;
        return await db.Table<ScheduledWorkout>()
            .Where(sw => sw.ProgramWorkoutId == programWorkoutId && sw.Date == target && sw.Status != ScheduledWorkoutStatus.Cancelled)
            .FirstOrDefaultAsync();
    }

    private static async Task<Dictionary<int, PlannedWorkoutSummary>> BuildSummariesAsync(
        SQLite.SQLiteAsyncConnection db,
        IEnumerable<int> workoutIds)
    {
        var ids = workoutIds.Distinct().ToList();
        if (ids.Count == 0)
            return [];

        var placeholders = string.Join(",", Enumerable.Repeat("?", ids.Count));
        var args = ids.Cast<object>().ToArray();

        var workouts = await db.QueryAsync<ProgramWorkout>(
            $"SELECT * FROM ProgramWorkout WHERE Id IN ({placeholders})", args);
        if (workouts.Count == 0)
            return [];

        var programIds = workouts.Select(w => w.ProgramId).Distinct().ToList();
        var progPlaceholders = string.Join(",", Enumerable.Repeat("?", programIds.Count));
        var progArgs = programIds.Cast<object>().ToArray();
        var programs = await db.QueryAsync<TrainingProgram>(
            $"SELECT * FROM TrainingProgram WHERE Id IN ({progPlaceholders})", progArgs);
        var programNames = programs.ToDictionary(p => p.Id, p => p.Name);

        var exercises = await db.QueryAsync<ProgramExerciseRow>(
            $"""
            SELECT pe.Id, pe.ProgramWorkoutId, pe.ExerciseId, e.Name AS ExerciseName, pe."Order",
                   pe.Sets, pe.Reps, pe.RepsMax, pe.Weight, pe.Rpe, pe.RpeMax
            FROM ProgramExercise pe
            INNER JOIN Exercise e ON e.Id = pe.ExerciseId
            WHERE pe.ProgramWorkoutId IN ({placeholders})
            ORDER BY pe.ProgramWorkoutId, pe."Order" ASC
            """,
            args);

        var exercisesByWorkout = exercises
            .GroupBy(e => e.ProgramWorkoutId)
            .ToDictionary(g => g.Key, g => g.ToList());

        var result = new Dictionary<int, PlannedWorkoutSummary>(workouts.Count);
        foreach (var workout in workouts)
        {
            var programName = programNames.TryGetValue(workout.ProgramId, out var name) ? name : "Программа";
            var list = new List<PlannedExerciseItem>();

            if (exercisesByWorkout.TryGetValue(workout.Id, out var rows))
            {
                foreach (var ex in rows)
                {
                    var planText = PlanTextFormatter.Format(
                        ex.Sets,
                        ex.Reps,
                        ex.RepsMax,
                        ex.Weight,
                        ex.Rpe,
                        ex.RpeMax);

                    list.Add(new PlannedExerciseItem
                    {
                        ExerciseId = ex.ExerciseId,
                        ExerciseName = ex.ExerciseName,
                        PlanText = planText
                    });
                }
            }

            result[workout.Id] = new PlannedWorkoutSummary
            {
                ProgramWorkoutId = workout.Id,
                ProgramId = workout.ProgramId,
                ProgramName = programName,
                WorkoutName = workout.Name,
                DayOfWeek = workout.DefaultDayOfWeek,
                ExerciseCount = list.Count,
                Exercises = list
            };
        }

        return result;
    }

    private sealed class ProgramExerciseRow
    {
        public int Id { get; set; }
        public int ProgramWorkoutId { get; set; }
        public int ExerciseId { get; set; }
        public string ExerciseName { get; set; } = string.Empty;
        public int Order { get; set; }
        public int Sets { get; set; }
        public int Reps { get; set; }
        public int? RepsMax { get; set; }
        public double? Weight { get; set; }
        public double? Rpe { get; set; }
        public double? RpeMax { get; set; }
    }
}
