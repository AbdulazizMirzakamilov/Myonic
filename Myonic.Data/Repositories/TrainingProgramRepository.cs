using Myonic.Core.Formatting;
using Myonic.Core.Models;
using Myonic.Core.Repositories;

namespace Myonic.Data.Repositories;

public sealed class TrainingProgramRepository : ITrainingProgramRepository
{
    private readonly MyonicDatabase _database;

    public TrainingProgramRepository(MyonicDatabase database) => _database = database;

    public async Task<int> GetCountAsync()
    {
        var db = await _database.GetConnectionAsync();
        return await db.ExecuteScalarAsync<int>("SELECT COUNT(*) FROM TrainingProgram WHERE IsArchived = 0");
    }

    public async Task<IReadOnlyList<ProgramSummary>> GetSummariesAsync()
    {
        var db = await _database.GetConnectionAsync();

        var items = await db.QueryAsync<ProgramSummary>(
            """
            SELECT p.Id, p.Name, p.Description,
                   (SELECT COUNT(*) FROM ProgramWorkout w WHERE w.ProgramId = p.Id) AS WorkoutCount
            FROM TrainingProgram p
            WHERE p.IsArchived = 0
            """);

        // Сортировка в C#, потому что ORDER BY в SQLite не умеет кириллицу без учёта регистра
        return items.OrderBy(p => p.Name, StringComparer.CurrentCultureIgnoreCase).ToList();
    }

    public async Task<TrainingProgram?> GetProgramAsync(int id)
    {
        var db = await _database.GetConnectionAsync();
        return await db.FindAsync<TrainingProgram>(id);
    }

    public async Task<IReadOnlyList<ProgramDetailOverview>> GetAllProgramOverviewsAsync()
    {
        var db = await _database.GetConnectionAsync();

        var programs = await db.Table<TrainingProgram>()
            .Where(p => !p.IsArchived)
            .ToListAsync();

        if (programs.Count == 0)
            return [];

        var workouts = await db.QueryAsync<ProgramWorkout>(
            """
            SELECT pw.* FROM ProgramWorkout pw
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            WHERE p.IsArchived = 0
            ORDER BY pw."Order" ASC
            """);

        var exerciseRows = await db.QueryAsync<ProgramWorkoutExercisePreview>(
            """
            SELECT pe.Id, pe.ProgramWorkoutId, pe.ExerciseId, e.Name AS ExerciseName,
                   pe."Order", pe.Sets, pe.Reps, pe.RepsMax, pe.Weight, pe.Rpe, pe.RpeMax, pe.RestSeconds, pe.Notes
            FROM ProgramExercise pe
            INNER JOIN ProgramWorkout pw ON pw.Id = pe.ProgramWorkoutId
            INNER JOIN TrainingProgram p ON p.Id = pw.ProgramId
            INNER JOIN Exercise e ON e.Id = pe.ExerciseId
            WHERE p.IsArchived = 0
            ORDER BY pw."Order" ASC, pe."Order" ASC
            """);

        return BuildProgramOverviews(programs, workouts, exerciseRows);
    }

    public async Task<ProgramDetailOverview?> GetProgramOverviewAsync(int programId)
    {
        var db = await _database.GetConnectionAsync();
        var program = await db.FindAsync<TrainingProgram>(programId);
        if (program is null) return null;

        var workouts = await db.Table<ProgramWorkout>()
            .Where(w => w.ProgramId == programId)
            .OrderBy(w => w.Order)
            .ToListAsync();

        var exerciseRows = await db.QueryAsync<ProgramWorkoutExercisePreview>(
            """
            SELECT pe.Id, pe.ProgramWorkoutId, pe.ExerciseId, e.Name AS ExerciseName,
                   pe."Order", pe.Sets, pe.Reps, pe.RepsMax, pe.Weight, pe.Rpe, pe.RpeMax, pe.RestSeconds, pe.Notes
            FROM ProgramExercise pe
            INNER JOIN ProgramWorkout pw ON pw.Id = pe.ProgramWorkoutId
            INNER JOIN Exercise e ON e.Id = pe.ExerciseId
            WHERE pw.ProgramId = ?
            ORDER BY pw."Order" ASC, pe."Order" ASC
            """,
            programId);

        return BuildProgramOverviews([program], workouts, exerciseRows).FirstOrDefault();
    }

    private static IReadOnlyList<ProgramDetailOverview> BuildProgramOverviews(
        IEnumerable<TrainingProgram> programs,
        IEnumerable<ProgramWorkout> workouts,
        IReadOnlyList<ProgramWorkoutExercisePreview> exerciseRows)
    {
        foreach (var row in exerciseRows)
        {
            row.SummaryText = PlanTextFormatter.Format(row.Sets, row.Reps, row.RepsMax, row.Weight, row.Rpe, row.RpeMax);
        }

        var byWorkout = exerciseRows
            .GroupBy(r => r.ProgramWorkoutId)
            .ToDictionary(g => g.Key, g => (IReadOnlyList<ProgramWorkoutExercisePreview>)g.ToList());

        var workoutsByProgram = workouts
            .GroupBy(w => w.ProgramId)
            .ToDictionary(g => g.Key, g => g.OrderBy(w => w.Order).ToList());

        var result = new List<ProgramDetailOverview>();
        foreach (var program in programs.OrderBy(p => p.Name, StringComparer.CurrentCultureIgnoreCase))
        {
            workoutsByProgram.TryGetValue(program.Id, out var programWorkouts);
            programWorkouts ??= [];

            var workoutOverviews = new List<ProgramWorkoutOverview>(programWorkouts.Count);
            foreach (var w in programWorkouts)
            {
                byWorkout.TryGetValue(w.Id, out var list);
                list ??= [];

                workoutOverviews.Add(new ProgramWorkoutOverview
                {
                    Id = w.Id,
                    ProgramId = w.ProgramId,
                    Name = w.Name,
                    Order = w.Order,
                    DefaultDayOfWeek = w.DefaultDayOfWeek,
                    ExerciseCount = list.Count,
                    TotalSets = list.Sum(x => x.Sets),
                    Exercises = list
                });
            }

            result.Add(new ProgramDetailOverview
            {
                Id = program.Id,
                Name = program.Name,
                Description = program.Description,
                Workouts = workoutOverviews
            });
        }

        return result;
    }

    public async Task<int> AddProgramAsync(TrainingProgram program)
    {
        program.Name = NormalizeName(program.Name, "Название программы");
        await EnsureProgramNameIsUniqueAsync(program.Name, exceptId: 0);

        var db = await _database.GetConnectionAsync();
        await db.InsertAsync(program);
        return program.Id;
    }

    public async Task UpdateProgramAsync(TrainingProgram program)
    {
        program.Name = NormalizeName(program.Name, "Название программы");
        await EnsureProgramNameIsUniqueAsync(program.Name, exceptId: program.Id);

        var db = await _database.GetConnectionAsync();
        await db.UpdateAsync(program);
    }

    public async Task DeleteProgramAsync(int id)
    {
        var db = await _database.GetConnectionAsync();
        // Тренировки и расписание удалятся каскадом, история сохранится
        await db.ExecuteAsync("DELETE FROM TrainingProgram WHERE Id = ?", id);
    }

    public async Task<IReadOnlyList<ProgramWorkout>> GetWorkoutsAsync(int programId)
    {
        var db = await _database.GetConnectionAsync();
        return await db.Table<ProgramWorkout>()
            .Where(w => w.ProgramId == programId)
            .OrderBy(w => w.Order)
            .ToListAsync();
    }

    public async Task<ProgramWorkout?> GetWorkoutAsync(int id)
    {
        var db = await _database.GetConnectionAsync();
        return await db.FindAsync<ProgramWorkout>(id);
    }

    public async Task<int> AddWorkoutAsync(ProgramWorkout workout)
    {
        workout.Name = NormalizeName(workout.Name, "Название тренировки");

        var db = await _database.GetConnectionAsync();
        var maxOrder = await db.ExecuteScalarAsync<int>(
            """SELECT COALESCE(MAX("Order"), 0) FROM ProgramWorkout WHERE ProgramId = ?""",
            workout.ProgramId);

        workout.Order = maxOrder + 1;
        await db.InsertAsync(workout);
        return workout.Id;
    }

    public async Task UpdateWorkoutAsync(ProgramWorkout workout)
    {
        workout.Name = NormalizeName(workout.Name, "Название тренировки");

        var db = await _database.GetConnectionAsync();
        await db.RunInTransactionAsync(conn =>
        {
            conn.Update(workout);

            var today = DateTime.Today;
            var futurePlanned = conn.Table<ScheduledWorkout>()
                .Where(sw => sw.ProgramWorkoutId == workout.Id
                    && sw.Status == ScheduledWorkoutStatus.Planned
                    && sw.Date >= today)
                .ToList();

            var activeScheduledIds = conn.Table<WorkoutSession>()
                .Where(ws => ws.FinishedAt == null && ws.ScheduledWorkoutId != null)
                .ToList()
                .Select(ws => ws.ScheduledWorkoutId!.Value)
                .ToHashSet();

            foreach (var sw in futurePlanned)
            {
                // Удаляем только автоматически сгенерированные немодифицированные записи,
                // чей день недели больше не совпадает с DefaultDayOfWeek
                if (sw.OriginalDate.HasValue
                    && sw.OriginalDate.Value.Date == sw.Date.Date
                    && !activeScheduledIds.Contains(sw.Id)
                    && sw.Date.DayOfWeek != workout.DefaultDayOfWeek)
                {
                    conn.Delete(sw);
                }
            }
        });
    }

    public async Task DeleteWorkoutAsync(int id)
    {
        var db = await _database.GetConnectionAsync();
        await db.ExecuteAsync("DELETE FROM ProgramWorkout WHERE Id = ?", id);
    }

    private static string NormalizeName(string name, string fieldTitle)
    {
        if (string.IsNullOrWhiteSpace(name))
            throw new ArgumentException($"{fieldTitle} не может быть пустым.", nameof(name));
        return name.Trim();
    }

    private async Task EnsureProgramNameIsUniqueAsync(string name, int exceptId)
    {
        var db = await _database.GetConnectionAsync();
        var existing = await db.QueryAsync<TrainingProgram>(
            "SELECT Id, Name FROM TrainingProgram WHERE IsArchived = 0 AND Id != ?", exceptId);
        if (existing.Any(p => p.Id != exceptId && string.Equals(p.Name, name, StringComparison.OrdinalIgnoreCase)))
            throw new InvalidOperationException($"Программа «{name}» уже существует.");
    }
}