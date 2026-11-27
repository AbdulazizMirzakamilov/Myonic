using Myonic.Core.Calendar;
using Myonic.Core.Formatting;
using Myonic.Core.Models;
using Myonic.Data;
using Myonic.Data.Repositories;
using Myonic.Data.Services;

namespace Myonic.Tests;

public class TrainingProgramRepositoryTests : IAsyncLifetime
{
    private readonly string _path =
        Path.Combine(Path.GetTempPath(), $"myonic-test-{Guid.NewGuid():N}.db3");
    private MyonicDatabase _db = null!;
    private TrainingProgramRepository _repo = null!;

    public Task InitializeAsync()
    {
        _db = new MyonicDatabase(_path);
        _repo = new TrainingProgramRepository(_db);
        return Task.CompletedTask;
    }

    public async Task DisposeAsync()
    {
        await _db.DisposeAsync();
        File.Delete(_path);
    }

    [Fact]
    public async Task AddProgram_TrimsName_AndAssignsId()
    {
        var id = await _repo.AddProgramAsync(new TrainingProgram { Name = "  Моя программа  " });

        var loaded = await _repo.GetProgramAsync(id);
        Assert.NotNull(loaded);
        Assert.Equal("Моя программа", loaded.Name);
    }

    [Fact]
    public async Task AddProgram_EmptyName_Throws()
    {
        await Assert.ThrowsAsync<ArgumentException>(
            () => _repo.AddProgramAsync(new TrainingProgram { Name = " " }));
    }

    [Fact]
    public async Task AddProgram_DuplicateName_IgnoringCase_Throws()
    {
        await _repo.AddProgramAsync(new TrainingProgram { Name = "Upper Lower" });

        await Assert.ThrowsAsync<InvalidOperationException>(
            () => _repo.AddProgramAsync(new TrainingProgram { Name = "upper lower" }));
    }

    [Fact]
    public async Task UpdateProgram_KeepingOwnName_IsAllowed()
    {
        var id = await _repo.AddProgramAsync(new TrainingProgram { Name = "Моя программа" });
        var program = (await _repo.GetProgramAsync(id))!;
        program.Description = "Новое описание";

        await _repo.UpdateProgramAsync(program);

        Assert.Equal("Новое описание", (await _repo.GetProgramAsync(id))!.Description);
    }

    [Fact]
    public async Task Summaries_ContainWorkoutCount_AndAreSortedByName()
    {
        var b = await _repo.AddProgramAsync(new TrainingProgram { Name = "бета" });
        var a = await _repo.AddProgramAsync(new TrainingProgram { Name = "Альфа" });
        await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = a, Name = "Upper" });
        await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = a, Name = "Lower" });

        var summaries = await _repo.GetSummariesAsync();

        Assert.Equal(["Альфа", "бета"], summaries.Select(s => s.Name));
        Assert.Equal(2, summaries[0].WorkoutCount);
        Assert.Equal(0, summaries[1].WorkoutCount);
    }

    [Fact]
    public async Task AddWorkout_AssignsIncreasingOrder()
    {
        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "P" });

        var first = await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = programId, Name = "A" });
        var second = await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = programId, Name = "B" });

        var workouts = await _repo.GetWorkoutsAsync(programId);
        Assert.Equal([first, second], workouts.Select(w => w.Id));
        Assert.Equal([1, 2], workouts.Select(w => w.Order));
    }

    [Theory]
    [InlineData(null)]
    [InlineData(DayOfWeek.Monday)]
    [InlineData(DayOfWeek.Sunday)]
    public async Task Workout_DefaultDayOfWeek_RoundTrips(DayOfWeek? day)
    {
        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "P" });
        var id = await _repo.AddWorkoutAsync(
            new ProgramWorkout { ProgramId = programId, Name = "A", DefaultDayOfWeek = day });

        var loaded = await _repo.GetWorkoutAsync(id);

        Assert.Equal(day, loaded!.DefaultDayOfWeek);
    }

    [Fact]
    public async Task DeleteProgram_CascadesToWorkouts_ButKeepsHistory()
    {
        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "P" });
        var workoutId = await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = programId, Name = "Upper" });

        var conn = await _db.GetConnectionAsync();
        var scheduled = new ScheduledWorkout { ProgramWorkoutId = workoutId, Date = DateTime.Today };
        await conn.InsertAsync(scheduled);
        var session = new WorkoutSession
        {
            ScheduledWorkoutId = scheduled.Id,
            Title = "Upper",
            StartedAt = DateTime.Now
        };
        await conn.InsertAsync(session);

        await _repo.DeleteProgramAsync(programId);

        Assert.Null(await _repo.GetWorkoutAsync(workoutId));
        Assert.Equal(0, await conn.Table<ScheduledWorkout>().CountAsync());

        var kept = await conn.GetAsync<WorkoutSession>(session.Id);
        Assert.Null(kept.ScheduledWorkoutId);
        Assert.Equal("Upper", kept.Title);
    }

    [Fact]
    public async Task GetCount_ReturnsAccurateCount()
    {
        var countBefore = await _repo.GetCountAsync();
        var id = await _repo.AddProgramAsync(new TrainingProgram { Name = "Active Program Unique" });
        var countAfter = await _repo.GetCountAsync();

        Assert.Equal(countBefore + 1, countAfter);

        await _repo.DeleteProgramAsync(id);
        Assert.Equal(countBefore, await _repo.GetCountAsync());
    }

    [Fact]
    public async Task GetProgramOverview_ReturnsWorkoutsWithExercisesAndTotals()
    {
        var exRepo = new ExerciseRepository(_db);
        var programExRepo = new ProgramExerciseRepository(_db);

        var programId = await _repo.AddProgramAsync(new TrainingProgram
        {
            Name = "Верх / Низ",
            Description = "4 тренировки в неделю"
        });

        var w1Id = await _repo.AddWorkoutAsync(new ProgramWorkout
        {
            ProgramId = programId,
            Name = "Верх тела А",
            DefaultDayOfWeek = DayOfWeek.Monday
        });
        var w2Id = await _repo.AddWorkoutAsync(new ProgramWorkout
        {
            ProgramId = programId,
            Name = "Низ тела А",
            DefaultDayOfWeek = DayOfWeek.Wednesday
        });

        var benchId = await exRepo.AddAsync(new Exercise { Name = "Тест Жим обзор" });
        var rowId = await exRepo.AddAsync(new Exercise { Name = "Тест Тяга обзор" });
        var squatId = await exRepo.AddAsync(new Exercise { Name = "Тест Присед обзор" });

        await programExRepo.AddAsync(new ProgramExercise { ProgramWorkoutId = w1Id, ExerciseId = benchId, Sets = 4, Reps = 8, Weight = 80 });
        await programExRepo.AddAsync(new ProgramExercise { ProgramWorkoutId = w1Id, ExerciseId = rowId, Sets = 3, Reps = 10 });
        await programExRepo.AddAsync(new ProgramExercise { ProgramWorkoutId = w2Id, ExerciseId = squatId, Sets = 5, Reps = 5, Weight = 120 });

        var overview = await _repo.GetProgramOverviewAsync(programId);

        Assert.NotNull(overview);
        Assert.Equal("Верх / Низ", overview.Name);
        Assert.Equal(2, overview.Workouts.Count);
        Assert.Equal(3, overview.TotalExercises);
        Assert.Equal(12, overview.TotalSets);

        var first = overview.Workouts[0];
        Assert.Equal("Верх тела А", first.Name);
        Assert.Equal(DayOfWeek.Monday, first.DefaultDayOfWeek);
        Assert.Equal(2, first.ExerciseCount);
        Assert.Equal(7, first.TotalSets);
        Assert.Equal(["Тест Жим обзор", "Тест Тяга обзор"], first.Exercises.Select(e => e.ExerciseName));
        Assert.Equal("4 × 8, 80 кг", first.Exercises[0].SummaryText);

        var second = overview.Workouts[1];
        Assert.Equal("Низ тела А", second.Name);
        Assert.Equal(1, second.ExerciseCount);
        Assert.Equal(5, second.TotalSets);
    }

    [Fact]
    public async Task GetProgramOverview_UnknownId_ReturnsNull()
    {
        Assert.Null(await _repo.GetProgramOverviewAsync(999999));
    }

    [Theory]
    [InlineData(0, "0 тренировок")]
    [InlineData(1, "1 тренировка")]
    [InlineData(2, "2 тренировки")]
    [InlineData(4, "4 тренировки")]
    [InlineData(5, "5 тренировок")]
    [InlineData(11, "11 тренировок")]
    [InlineData(21, "21 тренировка")]
    public void RussianPluralHelper_FormatsWorkoutsCorrectly(int count, string expected)
    {
        Assert.Equal(expected, RussianPluralHelper.Workouts(count));
    }

    [Fact]
    public async Task ReopenedExistingDatabase_AllowsMultipleAndDuplicateExercises_AndFullWorkoutLifecycle()
    {
        // 1. Первое открытие БД: создаём программу и тренировочный день
        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "Силовая" });
        var workoutId = await _repo.AddWorkoutAsync(new ProgramWorkout
        {
            ProgramId = programId,
            Name = "День А",
            DefaultDayOfWeek = DayOfWeek.Monday
        });

        var exRepo1 = new ExerciseRepository(_db);
        var peRepo1 = new ProgramExerciseRepository(_db);
        var ex1 = await exRepo1.AddAsync(new Exercise { Name = "Тест Упр 1" });
        var ex2 = await exRepo1.AddAsync(new Exercise { Name = "Тест Упр 2" });

        var pe1 = await peRepo1.AddAsync(new ProgramExercise { ProgramWorkoutId = workoutId, ExerciseId = ex1, Sets = 3, Reps = 8 });
        Assert.True(pe1 > 0);

        await _db.CloseConnectionAsync();

        // 2. Повторное открытие УЖЕ мигрированной БД (currentVersion == LatestVersion)
        await using var reopenedDb = new MyonicDatabase(_path);
        var peRepo2 = new ProgramExerciseRepository(reopenedDb);
        var sessionRepo2 = new WorkoutSessionRepository(reopenedDb);
        var prRepo2 = new PersonalRecordRepository(reopenedDb);

        // Добавляем 2-е (другое) и 3-е (такое же!) упражнения в тот же день программы
        var pe2 = await peRepo2.AddAsync(new ProgramExercise { ProgramWorkoutId = workoutId, ExerciseId = ex2, Sets = 4, Reps = 10 });
        var pe3 = await peRepo2.AddAsync(new ProgramExercise { ProgramWorkoutId = workoutId, ExerciseId = ex1, Sets = 2, Reps = 12 });

        Assert.True(pe2 > pe1);
        Assert.True(pe3 > pe2);

        // Редактируем и удаляем упражнение в программе
        var loadedPe2 = await peRepo2.GetByIdAsync(pe2);
        Assert.NotNull(loadedPe2);
        loadedPe2.Sets = 5;
        await peRepo2.UpdateAsync(loadedPe2);
        await peRepo2.DeleteAsync(pe2);

        var remaining = await peRepo2.GetByWorkoutIdAsync(workoutId);
        Assert.Equal([1, 2], remaining.Select(r => r.Order));

        // 3. Запуск и ОТМЕНА тренировки на повторно открытой БД
        var cancelledSessionId = await sessionRepo2.StartSessionFromProgramWorkoutAsync(workoutId);
        Assert.True(cancelledSessionId > 0);
        var cancelledDetail = await sessionRepo2.GetSessionDetailAsync(cancelledSessionId);
        Assert.NotNull(cancelledDetail);
        Assert.Equal(2, cancelledDetail.Exercises.Count);

        var tempSet = await sessionRepo2.AddSetAsync(cancelledDetail.Exercises[0].WorkoutExerciseId, 100, 5, 8.0);
        await prRepo2.CheckAndRecordNewPrsAsync(cancelledDetail.Exercises[0].WorkoutExerciseId, tempSet.Id, 100, 5);

        await sessionRepo2.DiscardSessionAsync(cancelledSessionId);
        Assert.Null(await sessionRepo2.GetActiveSessionSummaryAsync());
        Assert.Null(await sessionRepo2.GetSessionDetailAsync(cancelledSessionId));
        Assert.Equal(0, await prRepo2.GetCountAsync());
        Assert.Equal(0, await sessionRepo2.GetCompletedSessionsCountAsync());

        // 4. Запуск, добавление подхода и ЗАВЕРШЕНИЕ тренировки на повторно открытой БД
        var finishedSessionId = await sessionRepo2.StartSessionFromProgramWorkoutAsync(workoutId);
        Assert.True(finishedSessionId > 0);
        var finishedDetail = await sessionRepo2.GetSessionDetailAsync(finishedSessionId);
        Assert.NotNull(finishedDetail);

        var savedSet = await sessionRepo2.AddSetAsync(finishedDetail.Exercises[0].WorkoutExerciseId, 90, 8, 8.5);
        await prRepo2.CheckAndRecordNewPrsAsync(finishedDetail.Exercises[0].WorkoutExerciseId, savedSet.Id, 90, 8);
        await sessionRepo2.FinishSessionAsync(finishedSessionId);

        Assert.Null(await sessionRepo2.GetActiveSessionSummaryAsync());
        var completed = await sessionRepo2.GetSessionDetailAsync(finishedSessionId);
        Assert.NotNull(completed?.FinishedAt);
        Assert.Equal(1, await sessionRepo2.GetCompletedSessionsCountAsync());
        Assert.Equal(1, await prRepo2.GetCountAsync());
    }

    [Fact]
    public async Task ReopenedDatabase_HealsIdZeroProgramExerciseAndGhostActiveSession()
    {
        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "HealTest" });
        var workoutId = await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = programId, Name = "День 1" });
        var exRepo = new ExerciseRepository(_db);
        var exId = await exRepo.AddAsync(new Exercise { Name = "Тест Лечение" });

        // Симулируем битые строки Id = 0 от старой ошибки отсутствия AutoIncPK
        var conn = await _db.GetConnectionAsync();
        await conn.ExecuteAsync(
            """
            INSERT INTO ProgramExercise (Id, ProgramWorkoutId, ExerciseId, "Order", Sets, Reps)
            VALUES (0, ?, ?, 1, 3, 10)
            """,
            workoutId, exId);
        await conn.ExecuteAsync(
            """
            INSERT INTO WorkoutSession (Id, Title, StartedAt, FinishedAt)
            VALUES (0, 'Битая сессия', ?, NULL)
            """,
            DateTime.UtcNow);
        await _db.CloseConnectionAsync();

        // Повторное открытие должно вылечить Id = 0 и позволить без ошибок добавлять новые упражнения
        await using var healedDb = new MyonicDatabase(_path);
        var peRepo = new ProgramExerciseRepository(healedDb);
        var sessionRepo = new WorkoutSessionRepository(healedDb);

        Assert.Null(await sessionRepo.GetActiveSessionSummaryAsync());
        var list = await peRepo.GetByWorkoutIdAsync(workoutId);
        Assert.Single(list);
        Assert.True(list[0].Id > 0);

        var secondId = await peRepo.AddAsync(new ProgramExercise
        {
            ProgramWorkoutId = workoutId,
            ExerciseId = exId,
            Sets = 4,
            Reps = 8
        });
        Assert.True(secondId > list[0].Id);
    }

    [Fact]
    public async Task GetAllProgramOverviews_ReturnsMultipleProgramsSortedWithWorkoutsAndExercises()
    {
        var exRepo = new ExerciseRepository(_db);
        var peRepo = new ProgramExerciseRepository(_db);
        var exId = await exRepo.AddAsync(new Exercise { Name = "Тест Много Программ" });

        var p2 = await _repo.AddProgramAsync(new TrainingProgram { Name = "Сила", Description = "База" });
        var p1 = await _repo.AddProgramAsync(new TrainingProgram { Name = "Гипертрофия" });

        var w1 = await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = p1, Name = "День 1", DefaultDayOfWeek = DayOfWeek.Monday });
        await peRepo.AddAsync(new ProgramExercise { ProgramWorkoutId = w1, ExerciseId = exId, Sets = 4, Reps = 10 });

        await _repo.AddWorkoutAsync(new ProgramWorkout { ProgramId = p2, Name = "День А", DefaultDayOfWeek = DayOfWeek.Friday });

        var all = await _repo.GetAllProgramOverviewsAsync();

        Assert.Equal(["Гипертрофия", "Сила"], all.Select(p => p.Name));
        Assert.Equal(4, all[0].TotalSets);
        Assert.Single(all[0].Workouts);
        Assert.Equal(DayOfWeek.Monday, all[0].Workouts[0].DefaultDayOfWeek);
        Assert.Equal(DayOfWeek.Friday, all[1].Workouts[0].DefaultDayOfWeek);
    }

    [Fact]
    public async Task WeekdayAssignment_UpdatesScheduleIndicatorsAndPlannedWorkouts()
    {
        var scheduleRepo = new WorkoutScheduleRepository(_db);
        var sessionRepo = new WorkoutSessionRepository(_db);
        var calendarService = new CalendarService(sessionRepo, scheduleRepo);

        var programId = await _repo.AddProgramAsync(new TrainingProgram { Name = "Неделя" });
        var futureMonday = DateTime.Today.AddDays(1);
        while (futureMonday.DayOfWeek != DayOfWeek.Monday)
            futureMonday = futureMonday.AddDays(1);
        var futureWednesday = futureMonday.AddDays(2);

        // 1. Назначаем на Понедельник
        var workoutId = await _repo.AddWorkoutAsync(new ProgramWorkout
        {
            ProgramId = programId,
            Name = "Верх",
            DefaultDayOfWeek = DayOfWeek.Monday
        });

        var monIndicators = await calendarService.GetIndicatorsForRangeAsync(futureMonday, futureWednesday);
        Assert.True(monIndicators[futureMonday].HasPlanned);
        Assert.False(monIndicators[futureWednesday].HasPlanned);

        var monWorkouts = await calendarService.GetWorkoutsForDateAsync(futureMonday);
        Assert.Contains(monWorkouts, w => w.Title == "Верх" && w.Status == CalendarWorkoutStatus.Planned);

        // 2. Переносим привязку на Среду
        var loaded = (await _repo.GetWorkoutAsync(workoutId))!;
        loaded.DefaultDayOfWeek = DayOfWeek.Wednesday;
        await _repo.UpdateWorkoutAsync(loaded);

        var updatedIndicators = await calendarService.GetIndicatorsForRangeAsync(futureMonday, futureWednesday);
        Assert.False(updatedIndicators[futureMonday].HasPlanned);
        Assert.True(updatedIndicators[futureWednesday].HasPlanned);

        var wedWorkouts = await calendarService.GetWorkoutsForDateAsync(futureWednesday);
        Assert.Contains(wedWorkouts, w => w.Title == "Верх" && w.Status == CalendarWorkoutStatus.Planned);

        // 3. Снимаем привязку к дню недели
        loaded.DefaultDayOfWeek = null;
        await _repo.UpdateWorkoutAsync(loaded);

        var clearedIndicators = await calendarService.GetIndicatorsForRangeAsync(futureMonday, futureWednesday);
        Assert.False(clearedIndicators[futureMonday].HasPlanned);
        Assert.False(clearedIndicators[futureWednesday].HasPlanned);
    }
}