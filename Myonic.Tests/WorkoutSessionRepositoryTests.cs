using Myonic.Core.Models;
using Myonic.Data;
using Myonic.Data.Repositories;

namespace Myonic.Tests;

public class WorkoutSessionRepositoryTests : IAsyncLifetime
{
    private readonly string _path =
        Path.Combine(Path.GetTempPath(), $"myonic-session-test-{Guid.NewGuid():N}.db3");
    private MyonicDatabase _db = null!;
    private WorkoutSessionRepository _sessionRepo = null!;
    private int _programWorkoutId;
    private int _exerciseId;

    public async Task InitializeAsync()
    {
        _db = new MyonicDatabase(_path);
        _sessionRepo = new WorkoutSessionRepository(_db);

        var conn = await _db.GetConnectionAsync();

        var program = new TrainingProgram { Name = "Push Pull Legs" };
        await conn.InsertAsync(program);

        var workout = new ProgramWorkout
        {
            ProgramId = program.Id,
            Name = "Push Day",
            DefaultDayOfWeek = DayOfWeek.Monday
        };
        await conn.InsertAsync(workout);
        _programWorkoutId = workout.Id;

        var ex = await conn.Table<Exercise>().FirstAsync();
        _exerciseId = ex.Id;

        var pe = new ProgramExercise
        {
            ProgramWorkoutId = _programWorkoutId,
            ExerciseId = _exerciseId,
            Order = 1,
            Sets = 3,
            Reps = 8,
            RepsMax = 10,
            Weight = 80,
            Rpe = 7.5,
            RpeMax = 8.5
        };
        await conn.InsertAsync(pe);
    }

    public async Task DisposeAsync()
    {
        await _db.DisposeAsync();
        File.Delete(_path);
    }

    [Fact]
    public async Task StartSession_CopiesProgramExercisesWithPlanSnapshots()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);

        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        Assert.NotNull(detail);
        Assert.Equal("Push Day", detail.Title);
        Assert.Null(detail.FinishedAt);
        Assert.Single(detail.Exercises);

        var ex = detail.Exercises[0];
        Assert.Equal(3, ex.PlannedSets);
        Assert.Equal(8, ex.PlannedReps);
        Assert.Equal(10, ex.PlannedRepsMax);
        Assert.Equal(80, ex.PlannedWeight);
        Assert.Equal(7.5, ex.PlannedRpe);
        Assert.Equal(8.5, ex.PlannedRpeMax);
        Assert.Equal("3 × 8–10, 80 кг @ 7.5–8.5", ex.PlanText);
    }

    [Fact]
    public async Task AddSet_AssignsSequentialNumbers_AndStoresValues()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);
        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        var weId = detail!.Exercises[0].WorkoutExerciseId;

        var s1 = await _sessionRepo.AddSetAsync(weId, 80, 8, 8.0);
        var s2 = await _sessionRepo.AddSetAsync(weId, 80, 9, 8.5);

        Assert.Equal(1, s1.SetNumber);
        Assert.Equal(2, s2.SetNumber);

        var updatedDetail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        var sets = updatedDetail!.Exercises[0].Sets;
        Assert.Equal(2, sets.Count);
        Assert.Equal(80, sets[0].Weight);
        Assert.Equal(8, sets[0].Reps);
        Assert.Equal(8.0, sets[0].Rpe);
    }

    [Fact]
    public async Task DeleteSet_RecompactsNumbers()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);
        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        var weId = detail!.Exercises[0].WorkoutExerciseId;

        var s1 = await _sessionRepo.AddSetAsync(weId, 80, 8, null);
        var s2 = await _sessionRepo.AddSetAsync(weId, 80, 8, null);
        var s3 = await _sessionRepo.AddSetAsync(weId, 80, 8, null);

        await _sessionRepo.DeleteSetAsync(s2.Id);

        var updatedDetail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        var sets = updatedDetail!.Exercises[0].Sets;
        Assert.Equal(2, sets.Count);
        Assert.Equal(1, sets[0].SetNumber);
        Assert.Equal(s1.Id, sets[0].Id);
        Assert.Equal(2, sets[1].SetNumber);
        Assert.Equal(s3.Id, sets[1].Id);
    }

    [Fact]
    public async Task FinishSession_SetsFinishedAt_AndAppearsInPastSessions()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);
        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        await _sessionRepo.AddSetAsync(detail!.Exercises[0].WorkoutExerciseId, 80, 8, 8.0);

        var active = await _sessionRepo.GetActiveSessionSummaryAsync();
        Assert.NotNull(active);
        Assert.Equal(sessionId, active.Id);

        await _sessionRepo.FinishSessionAsync(sessionId, "Отличная тренировка!");

        var activeAfterFinish = await _sessionRepo.GetActiveSessionSummaryAsync();
        Assert.Null(activeAfterFinish);

        var pastSessions = await _sessionRepo.GetPastSessionsAsync();
        Assert.Single(pastSessions);
        Assert.Equal(sessionId, pastSessions[0].Id);
        Assert.Equal("Push Day", pastSessions[0].Title);
        Assert.Equal(1, pastSessions[0].CompletedSetsCount);
        Assert.Equal(1, pastSessions[0].ExerciseCount);
    }

    [Fact]
    public async Task DiscardSession_DeletesEntireSession()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);
        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        await _sessionRepo.AddSetAsync(detail!.Exercises[0].WorkoutExerciseId, 80, 8, null);

        await _sessionRepo.DiscardSessionAsync(sessionId);

        var loaded = await _sessionRepo.GetSessionDetailAsync(sessionId);
        Assert.Null(loaded);
    }

    [Fact]
    public async Task StartEmptySession_AllowsAddingExercisesAndCompleting()
    {
        var sessionId = await _sessionRepo.StartEmptySessionAsync("Фулбоди экспресс");
        Assert.True(sessionId > 0);

        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        Assert.NotNull(detail);
        Assert.Equal("Фулбоди экспресс", detail.Title);
        Assert.Empty(detail.Exercises);

        var addedExercise = await _sessionRepo.AddExerciseToSessionAsync(sessionId, _exerciseId);
        Assert.NotNull(addedExercise);
        Assert.Equal(1, addedExercise.Order);
        Assert.Equal(_exerciseId, addedExercise.ExerciseId);

        var updatedDetail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        Assert.Single(updatedDetail!.Exercises);

        await _sessionRepo.AddSetAsync(addedExercise.WorkoutExerciseId, 100, 5, 8.5);
        await _sessionRepo.FinishSessionAsync(sessionId);

        var past = await _sessionRepo.GetPastSessionsAsync();
        Assert.Contains(past, p => p.Id == sessionId && p.CompletedSetsCount == 1);
    }

    [Fact]
    public async Task GetSessionsForDate_And_GetCompletedSessionDates_ReturnCorrectData()
    {
        var sessionId = await _sessionRepo.StartEmptySessionAsync("Утренняя тренировка");
        var added = await _sessionRepo.AddExerciseToSessionAsync(sessionId, _exerciseId);
        await _sessionRepo.AddSetAsync(added.WorkoutExerciseId, 70, 10, null);
        await _sessionRepo.FinishSessionAsync(sessionId);

        var today = DateTime.UtcNow.Date;
        var dates = await _sessionRepo.GetCompletedSessionDatesAsync(today.AddDays(-1), today.AddDays(1));
        Assert.Contains(today, dates);

        var daySessions = await _sessionRepo.GetSessionsForDateAsync(today);
        Assert.Contains(daySessions, s => s.Id == sessionId && s.Title == "Утренняя тренировка");
    }

    [Fact]
    public async Task GetExerciseHistory_ReturnsCorrectHistoryAndMaxStats()
    {
        // Session 1: 80kg x 8, 80kg x 7
        var session1Id = await _sessionRepo.StartEmptySessionAsync("Грудь 1");
        var we1 = await _sessionRepo.AddExerciseToSessionAsync(session1Id, _exerciseId);
        await _sessionRepo.AddSetAsync(we1.WorkoutExerciseId, 80, 8, 8.0);
        await _sessionRepo.AddSetAsync(we1.WorkoutExerciseId, 80, 7, 8.5);
        await _sessionRepo.FinishSessionAsync(session1Id);

        // Session 2: 90kg x 5, 100kg x 1
        var session2Id = await _sessionRepo.StartEmptySessionAsync("Грудь 2");
        var we2 = await _sessionRepo.AddExerciseToSessionAsync(session2Id, _exerciseId);
        await _sessionRepo.AddSetAsync(we2.WorkoutExerciseId, 90, 5, 8.0);
        await _sessionRepo.AddSetAsync(we2.WorkoutExerciseId, 100, 1, 9.5);
        await _sessionRepo.FinishSessionAsync(session2Id);

        var history = await _sessionRepo.GetExerciseHistoryAsync(_exerciseId);

        Assert.Equal(_exerciseId, history.ExerciseId);
        Assert.Equal(2, history.TotalSessionsCount);
        Assert.Equal(4, history.TotalSetsCount);
        Assert.Equal(100.0, history.AllTimeMaxWeight);
        // Для жима лёжа AllTimeBest1Rm рассчитывается как среднее по формулам (90 кг x 5 дает 103.9 кг > 100 кг x 1)
        Assert.Equal(105.0, history.AllTimeBest1Rm);
        Assert.Equal(2, history.Sessions.Count);
        Assert.Equal("Грудь 2", history.Sessions[0].WorkoutTitle);
        Assert.Equal(2, history.Sessions[0].Sets.Count);
    }

    [Fact]
    public async Task GetCompletedSessionsCount_ReturnsAccurateCount()
    {
        var countBefore = await _sessionRepo.GetCompletedSessionsCountAsync();

        var s1 = await _sessionRepo.StartEmptySessionAsync("S1");
        await _sessionRepo.FinishSessionAsync(s1);

        var s2 = await _sessionRepo.StartEmptySessionAsync("S2");
        await _sessionRepo.FinishSessionAsync(s2);

        // Active session should not be counted
        await _sessionRepo.StartEmptySessionAsync("S3_Active");

        var countAfter = await _sessionRepo.GetCompletedSessionsCountAsync();
        Assert.Equal(countBefore + 2, countAfter);
    }

    [Fact]
    public async Task GetAnalyticsSummary_WhenNoCompletedSessions_ReturnsEmptySummary()
    {
        var summary = await _sessionRepo.GetAnalyticsSummaryAsync(AnalyticsPeriod.Days30);
        Assert.Equal(0, summary.TotalWorkouts);
        Assert.Equal(0, summary.TotalVolumeKg);
        Assert.Equal(0, summary.TotalSets);
        Assert.Equal(0, summary.TotalReps);
        Assert.Equal("0 кг", summary.FormattedTotalVolume);
    }

    [Fact]
    public async Task GetAnalyticsSummary_CalculatesAccurateVolumeSetsAndWeeklyBuckets()
    {
        var sessionId = await _sessionRepo.StartEmptySessionAsync("Тест объёма");
        var we = await _sessionRepo.AddExerciseToSessionAsync(sessionId, _exerciseId);
        await _sessionRepo.AddSetAsync(we.WorkoutExerciseId, 100, 8, 8.0); // 800 kg
        await _sessionRepo.AddSetAsync(we.WorkoutExerciseId, 100, 8, 8.5); // 800 kg
        await _sessionRepo.AddSetAsync(we.WorkoutExerciseId, 50, 10, 7.0);  // 500 kg -> Total 2100 kg
        await _sessionRepo.FinishSessionAsync(sessionId);

        var summary = await _sessionRepo.GetAnalyticsSummaryAsync(AnalyticsPeriod.Days30);

        Assert.True(summary.TotalWorkouts >= 1);
        Assert.Equal(3, summary.TotalSets);
        Assert.Equal(26, summary.TotalReps);
        Assert.Equal(2100.0, summary.TotalVolumeKg);
        Assert.Equal("2.1 т", summary.FormattedTotalVolume);
        Assert.NotEmpty(summary.WeeklyPoints);
        Assert.NotEmpty(summary.MuscleDistribution);
    }

    [Fact]
    public async Task GetAnalyticsSummary_RespectsPeriodFiltering()
    {
        // 1. Current session
        var s1 = await _sessionRepo.StartEmptySessionAsync("Текущая сессия");
        var we1 = await _sessionRepo.AddExerciseToSessionAsync(s1, _exerciseId);
        await _sessionRepo.AddSetAsync(we1.WorkoutExerciseId, 80, 10, 8.0);
        await _sessionRepo.FinishSessionAsync(s1);

        // 2. Old session (finished 60 days ago)
        var s2 = await _sessionRepo.StartEmptySessionAsync("Старая сессия");
        var we2 = await _sessionRepo.AddExerciseToSessionAsync(s2, _exerciseId);
        await _sessionRepo.AddSetAsync(we2.WorkoutExerciseId, 80, 10, 8.0);
        await _sessionRepo.FinishSessionAsync(s2);

        // Backdate s2 to 60 days ago in DB
        var conn = await _db.GetConnectionAsync();
        var oldDate = DateTime.UtcNow.AddDays(-60);
        await conn.ExecuteAsync("UPDATE WorkoutSession SET StartedAt = ?, FinishedAt = ? WHERE Id = ?", oldDate, oldDate.AddHours(1), s2);

        var summary30 = await _sessionRepo.GetAnalyticsSummaryAsync(AnalyticsPeriod.Days30);
        var summary90 = await _sessionRepo.GetAnalyticsSummaryAsync(AnalyticsPeriod.Days90);

        Assert.Equal(1, summary30.TotalWorkouts);
        Assert.Equal(2, summary90.TotalWorkouts);
    }

    [Theory]
    [InlineData((int)MuscleGroup.Chest, "Произвольное", "Грудь")]
    [InlineData((int)MuscleGroup.Back, "Жим", "Спина")]
    [InlineData((int)MuscleGroup.Shoulders, "Что угодно", "Плечи")]
    [InlineData((int)MuscleGroup.Quadriceps, "Упражнение", "Квадрицепсы")]
    public void ResolveMuscleGroupDisplayName_WithExplicitGroup_ReturnsEnumDisplayText(int groupValue, string exerciseName, string expected)
    {
        var result = WorkoutSessionRepository.ResolveMuscleGroupDisplayName(groupValue, exerciseName);
        Assert.Equal(expected, result);
    }

    [Theory]
    [InlineData(0, "Жим лёжа", "Грудь")]
    [InlineData(0, "Подтягивания", "Спина")]
    [InlineData(0, "Приседания со штангой", "Квадрицепсы")]
    [InlineData(0, "Французский жим", "Трицепс")]
    [InlineData(0, "Подъём на носки стоя", "Икры")]
    public void ResolveMuscleGroupDisplayName_LegacyExerciseWithZeroGroup_ResolvesByCanonicalDictionary(int groupValue, string exerciseName, string expected)
    {
        var result = WorkoutSessionRepository.ResolveMuscleGroupDisplayName(groupValue, exerciseName);
        Assert.Equal(expected, result);
    }

    [Fact]
    public void ResolveMuscleGroupDisplayName_UnknownExerciseWithZeroGroup_ReturnsUnspecified()
    {
        var result = WorkoutSessionRepository.ResolveMuscleGroupDisplayName(0, "Кастомное редкое упражнение");
        Assert.Equal("Не указана", result);
    }

    [Fact]
    public async Task GetSessionDetailAsync_MultipleExercisesAndSets_CorrectlyGroupsBatchedSets()
    {
        var sessionId = await _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId);
        var conn = await _db.GetConnectionAsync();

        var ex2 = new Exercise { Name = "Incline Dumbbell Press", Type = ExerciseType.Isolation };
        await conn.InsertAsync(ex2);

        var we2 = new WorkoutExercise { WorkoutSessionId = sessionId, ExerciseId = ex2.Id, Order = 2 };
        await conn.InsertAsync(we2);

        // Session already has one exercise from program (we1). Add sets to both exercises.
        var exercises = await conn.Table<WorkoutExercise>().Where(w => w.WorkoutSessionId == sessionId).ToListAsync();
        var we1 = exercises.First(e => e.ExerciseId == _exerciseId);

        await conn.InsertAsync(new SetEntry { WorkoutExerciseId = we1.Id, SetNumber = 1, Weight = 80, Reps = 8 });
        await conn.InsertAsync(new SetEntry { WorkoutExerciseId = we1.Id, SetNumber = 2, Weight = 85, Reps = 6 });

        await conn.InsertAsync(new SetEntry { WorkoutExerciseId = we2.Id, SetNumber = 1, Weight = 30, Reps = 10 });
        await conn.InsertAsync(new SetEntry { WorkoutExerciseId = we2.Id, SetNumber = 2, Weight = 32, Reps = 10 });
        await conn.InsertAsync(new SetEntry { WorkoutExerciseId = we2.Id, SetNumber = 3, Weight = 34, Reps = 8 });

        var detail = await _sessionRepo.GetSessionDetailAsync(sessionId);
        Assert.NotNull(detail);
        Assert.Equal(2, detail.Exercises.Count);

        var loadedWe1 = detail.Exercises.First(e => e.WorkoutExerciseId == we1.Id);
        Assert.Equal(2, loadedWe1.Sets.Count);
        Assert.Equal(80, loadedWe1.Sets[0].Weight);
        Assert.Equal(85, loadedWe1.Sets[1].Weight);

        var loadedWe2 = detail.Exercises.First(e => e.WorkoutExerciseId == we2.Id);
        Assert.Equal(3, loadedWe2.Sets.Count);
        Assert.Equal(30, loadedWe2.Sets[0].Weight);
        Assert.Equal(32, loadedWe2.Sets[1].Weight);
        Assert.Equal(34, loadedWe2.Sets[2].Weight);
    }

    [Fact]
    public async Task ConcurrentStartSessionFromProgramWorkout_LeavesOnlySingleActiveSession()
    {
        var tasks = Enumerable.Range(0, 5)
            .Select(_ => _sessionRepo.StartSessionFromProgramWorkoutAsync(_programWorkoutId));

        var sessionIds = await Task.WhenAll(tasks);

        var conn = await _db.GetConnectionAsync();
        var activeSessions = await conn.Table<WorkoutSession>()
            .Where(s => s.FinishedAt == null)
            .ToListAsync();

        Assert.Single(activeSessions);
        Assert.Contains(activeSessions[0].Id, sessionIds);

        await _sessionRepo.DiscardSessionAsync(activeSessions[0].Id);
        Assert.Null(await _sessionRepo.GetActiveSessionSummaryAsync());
    }

    [Fact]
    public async Task DiscardSession_ClearsDanglingActiveSessions_SoNoActiveRemains()
    {
        var conn = await _db.GetConnectionAsync();
        var s1 = new WorkoutSession { Title = "Dangling 1", StartedAt = DateTime.UtcNow.AddMinutes(-10) };
        var s2 = new WorkoutSession { Title = "Dangling 2", StartedAt = DateTime.UtcNow };
        await conn.InsertAsync(s1);
        await conn.InsertAsync(s2);

        await _sessionRepo.DiscardSessionAsync(s2.Id);

        Assert.Null(await _sessionRepo.GetActiveSessionSummaryAsync());
    }
}
