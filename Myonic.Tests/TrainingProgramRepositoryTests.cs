using Myonic.Core.Formatting;
using Myonic.Core.Models;
using Myonic.Data;
using Myonic.Data.Repositories;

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
}