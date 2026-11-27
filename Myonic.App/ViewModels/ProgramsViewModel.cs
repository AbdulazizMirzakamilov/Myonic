using System.Collections.ObjectModel;
using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using CommunityToolkit.Mvvm.Messaging;
using Myonic.Core.Formatting;
using Myonic.Core.Repositories;
using Myonic.Pages;
using Myonic.Services;

namespace Myonic.ViewModels;

public sealed partial class ProgramSelectorItem : ObservableObject
{
    public int Id { get; init; }
    public string Name { get; init; } = string.Empty;
    public int WorkoutCount { get; init; }

    [ObservableProperty]
    private bool _isSelected;
}

public sealed class ProgramScheduleDayItem
{
    public string ShortName { get; init; } = string.Empty;
    public bool HasWorkout { get; init; }
}

public sealed class WorkoutDayCardItem
{
    public int Id { get; init; }
    public int Order { get; init; }
    public string Name { get; init; } = string.Empty;
    public string DayBadgeText { get; init; } = string.Empty;
    public bool HasAssignedDay { get; init; }
    public string ScheduleSubtitle { get; init; } = string.Empty;
    public IReadOnlyList<ProgramWorkoutExercisePreview> PreviewExercises { get; init; } = [];
    public bool HasExercises => PreviewExercises.Count > 0;
    public bool HasNoExercises => !HasExercises;
    public bool HasMoreExercises { get; init; }
    public string MoreExercisesText { get; init; } = string.Empty;
}

public partial class ProgramsViewModel : ObservableObject, IHasActiveWorkoutTracker
{
    internal const string SelectedProgramPrefKey = "selected_training_program_id";
    private const int MaxPreviewExercises = 4;

    private readonly ITrainingProgramRepository _repository;
    private readonly IWorkoutSessionRepository _sessionRepository;
    private int? _selectedProgramId;
    private bool _isStartingWorkout;

    [ObservableProperty]
    private bool _hasPrograms;

    [ObservableProperty]
    private bool _hasNoPrograms = true;

    [ObservableProperty]
    private bool _hasMultiplePrograms;

    [ObservableProperty]
    private string _headerTitle = "Программа тренировок";

    [ObservableProperty]
    private string _selectedProgramName = string.Empty;

    [ObservableProperty]
    private string? _selectedProgramDescription;

    [ObservableProperty]
    private bool _hasSelectedDescription;

    [ObservableProperty]
    private int _selectedWorkoutCount;

    [ObservableProperty]
    private int _selectedExerciseCount;

    [ObservableProperty]
    private int _selectedTotalSets;

    [ObservableProperty]
    private string _weeklyCadenceText = string.Empty;

    [ObservableProperty]
    private bool _hasSelectedWorkouts;

    [ObservableProperty]
    private bool _hasNoSelectedWorkouts = true;

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay0 = new() { ShortName = "Пн" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay1 = new() { ShortName = "Вт" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay2 = new() { ShortName = "Ср" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay3 = new() { ShortName = "Чт" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay4 = new() { ShortName = "Пт" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay5 = new() { ShortName = "Сб" };

    [ObservableProperty]
    private ProgramScheduleDayItem _weekDay6 = new() { ShortName = "Вс" };

    public IActiveWorkoutTracker ActiveWorkoutTracker { get; }

    public ProgramsViewModel(
        ITrainingProgramRepository repository,
        IWorkoutSessionRepository sessionRepository,
        IActiveWorkoutTracker? activeWorkoutTracker = null)
    {
        _repository = repository;
        _sessionRepository = sessionRepository;
        ActiveWorkoutTracker = activeWorkoutTracker ?? new ActiveWorkoutTracker(sessionRepository);
    }

    public ObservableCollection<ProgramSelectorItem> Programs { get; } = [];
    public ObservableCollection<WorkoutDayCardItem> SelectedWorkouts { get; } = [];

    [RelayCommand]
    private async Task LoadAsync()
    {
        await ActiveWorkoutTracker.RefreshAsync();

        var items = await _repository.GetSummariesAsync();
        var preferredId = GetPreferredProgramId();

        if (preferredId.HasValue && items.Any(p => p.Id == preferredId.Value))
        {
            _selectedProgramId = preferredId.Value;
        }
        else if (!_selectedProgramId.HasValue || !items.Any(p => p.Id == _selectedProgramId.Value))
        {
            _selectedProgramId = items.FirstOrDefault()?.Id;
        }

        Programs.Clear();
        foreach (var item in items)
        {
            Programs.Add(new ProgramSelectorItem
            {
                Id = item.Id,
                Name = item.Name,
                WorkoutCount = item.WorkoutCount,
                IsSelected = item.Id == _selectedProgramId
            });
        }

        HasPrograms = Programs.Count > 0;
        HasNoPrograms = !HasPrograms;
        HasMultiplePrograms = Programs.Count > 1;
        HeaderTitle = HasMultiplePrograms ? "Мои программы" : "Программа тренировок";

        if (_selectedProgramId.HasValue)
        {
            SavePreferredProgramId(_selectedProgramId.Value);
            await LoadSelectedProgramOverviewAsync(_selectedProgramId.Value);
        }
        else
        {
            ClearSelectedProgram();
        }
    }

    [RelayCommand]
    private async Task SelectProgramAsync(ProgramSelectorItem? item)
    {
        if (item == null || item.Id == _selectedProgramId) return;

        _selectedProgramId = item.Id;
        SavePreferredProgramId(item.Id);

        foreach (var p in Programs)
            p.IsSelected = p.Id == item.Id;

        await LoadSelectedProgramOverviewAsync(item.Id);
    }

    private async Task LoadSelectedProgramOverviewAsync(int programId)
    {
        var overview = await _repository.GetProgramOverviewAsync(programId);
        if (overview is null)
        {
            ClearSelectedProgram();
            return;
        }

        SelectedProgramName = overview.Name;
        SelectedProgramDescription = string.IsNullOrWhiteSpace(overview.Description)
            ? null
            : overview.Description.Trim();
        HasSelectedDescription = !string.IsNullOrWhiteSpace(SelectedProgramDescription);

        SelectedWorkoutCount = overview.Workouts.Count;
        SelectedExerciseCount = overview.TotalExercises;
        SelectedTotalSets = overview.TotalSets;

        var scheduledDays = overview.Workouts
            .Where(w => w.DefaultDayOfWeek.HasValue)
            .Select(w => w.DefaultDayOfWeek!.Value)
            .ToHashSet();

        WeekDay0 = new ProgramScheduleDayItem { ShortName = "Пн", HasWorkout = scheduledDays.Contains(DayOfWeek.Monday) };
        WeekDay1 = new ProgramScheduleDayItem { ShortName = "Вт", HasWorkout = scheduledDays.Contains(DayOfWeek.Tuesday) };
        WeekDay2 = new ProgramScheduleDayItem { ShortName = "Ср", HasWorkout = scheduledDays.Contains(DayOfWeek.Wednesday) };
        WeekDay3 = new ProgramScheduleDayItem { ShortName = "Чт", HasWorkout = scheduledDays.Contains(DayOfWeek.Thursday) };
        WeekDay4 = new ProgramScheduleDayItem { ShortName = "Пт", HasWorkout = scheduledDays.Contains(DayOfWeek.Friday) };
        WeekDay5 = new ProgramScheduleDayItem { ShortName = "Сб", HasWorkout = scheduledDays.Contains(DayOfWeek.Saturday) };
        WeekDay6 = new ProgramScheduleDayItem { ShortName = "Вс", HasWorkout = scheduledDays.Contains(DayOfWeek.Sunday) };

        if (scheduledDays.Count > 0)
        {
            var orderedShortNames = WeekdayHelper.OrderedWeekDays
                .Where(d => scheduledDays.Contains(d))
                .Select(d => WeekdayHelper.ToShortText(d));
            WeeklyCadenceText = $"Дни по расписанию: {string.Join(", ", orderedShortNames)}";
        }
        else
        {
            WeeklyCadenceText = "Гибкий график — привязка к дням недели не задана";
        }

        SelectedWorkouts.Clear();
        foreach (var w in overview.Workouts)
        {
            var hasDay = w.DefaultDayOfWeek.HasValue;
            var dayBadge = hasDay
                ? WeekdayHelper.ToShortText(w.DefaultDayOfWeek)
                : $"День {w.Order}";

            var scheduleText = WeekdayHelper.ToSchedulePhrase(w.DefaultDayOfWeek);
            var volumeText = w.ExerciseCount > 0
                ? $"{RussianPluralHelper.Exercises(w.ExerciseCount)} · {RussianPluralHelper.Sets(w.TotalSets)}"
                : "Пока без упражнений";

            var preview = w.Exercises.Take(MaxPreviewExercises).ToList();
            var remaining = w.Exercises.Count - preview.Count;

            SelectedWorkouts.Add(new WorkoutDayCardItem
            {
                Id = w.Id,
                Order = w.Order,
                Name = w.Name,
                DayBadgeText = dayBadge,
                HasAssignedDay = hasDay,
                ScheduleSubtitle = $"{scheduleText} · {volumeText}",
                PreviewExercises = preview,
                HasMoreExercises = remaining > 0,
                MoreExercisesText = remaining > 0
                    ? $"И ещё {RussianPluralHelper.Exercises(remaining)}"
                    : string.Empty
            });
        }

        HasSelectedWorkouts = SelectedWorkouts.Count > 0;
        HasNoSelectedWorkouts = !HasSelectedWorkouts;
    }

    private void ClearSelectedProgram()
    {
        SelectedProgramName = string.Empty;
        SelectedProgramDescription = null;
        HasSelectedDescription = false;
        SelectedWorkoutCount = 0;
        SelectedExerciseCount = 0;
        SelectedTotalSets = 0;
        WeeklyCadenceText = string.Empty;
        SelectedWorkouts.Clear();
        HasSelectedWorkouts = false;
        HasNoSelectedWorkouts = true;
    }

    [RelayCommand]
    private Task AddAsync() => Shell.Current.GoToAsync(nameof(ProgramEditPage));

    [RelayCommand]
    private async Task ManageProgramAsync()
    {
        if (!_selectedProgramId.HasValue) return;

        const string optEdit = "Редактировать программу";
        const string optCreate = "Создать ещё программу";
        const string optDelete = "Удалить эту программу";

        var choice = await Shell.Current.DisplayActionSheetAsync(
            SelectedProgramName,
            "Отмена",
            optDelete,
            optEdit,
            optCreate);

        if (choice == optEdit)
        {
            await Shell.Current.GoToAsync($"{nameof(ProgramEditPage)}?id={_selectedProgramId.Value}");
        }
        else if (choice == optCreate)
        {
            await Shell.Current.GoToAsync(nameof(ProgramEditPage));
        }
        else if (choice == optDelete)
        {
            var confirmed = await Shell.Current.DisplayAlertAsync(
                "Удалить программу",
                $"Удалить «{SelectedProgramName}»? Все тренировочные дни в ней будут удалены, история тренировок сохранится.",
                "Удалить", "Отмена");
            if (!confirmed) return;

            await _repository.DeleteProgramAsync(_selectedProgramId.Value);
            _selectedProgramId = null;
            ClearPreferredProgramId();
            WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Programs | DataChangeKind.Schedule));
            await LoadAsync();
        }
    }

    [RelayCommand]
    private Task AddWorkoutAsync()
    {
        if (!_selectedProgramId.HasValue) return Task.CompletedTask;

        return Shell.Current.GoToAsync(
            nameof(WorkoutEditPage),
            new Dictionary<string, object>
            {
                ["programId"] = _selectedProgramId.Value,
                ["defaultName"] = $"День {SelectedWorkouts.Count + 1}"
            });
    }

    [RelayCommand]
    private Task OpenWorkoutAsync(WorkoutDayCardItem? item)
    {
        if (item is null) return Task.CompletedTask;
        return Shell.Current.GoToAsync($"{nameof(WorkoutEditPage)}?id={item.Id}");
    }

    [RelayCommand]
    private async Task StartWorkoutAsync(WorkoutDayCardItem? item)
    {
        if (_isStartingWorkout || item is null) return;

        _isStartingWorkout = true;
        try
        {
            var active = await _sessionRepository.GetActiveSessionSummaryAsync();
            if (active != null)
            {
                var proceed = await Shell.Current.DisplayAlertAsync(
                    "Тренировка уже идет",
                    $"Сейчас активна тренировка «{active.Title}». Открыть её?",
                    "Открыть", "Отмена");
                if (proceed)
                {
                    await Shell.Current.GoToAsync($"{nameof(ActiveWorkoutPage)}?sessionId={active.Id}");
                }
                return;
            }

            var sessionId = await _sessionRepository.StartSessionFromProgramWorkoutAsync(item.Id);
            ActiveWorkoutTracker.NotifySessionStarted(sessionId, item.Name);
            await Shell.Current.GoToAsync(
                nameof(ActiveWorkoutPage),
                new Dictionary<string, object>
                {
                    ["sessionId"] = sessionId
                });
        }
        catch (Exception ex)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", $"Не удалось начать тренировку: {ex.Message}", "OK");
        }
        finally
        {
            _isStartingWorkout = false;
        }
    }

    internal static int? GetPreferredProgramId()
    {
        try
        {
            var val = Preferences.Get(SelectedProgramPrefKey, 0);
            return val > 0 ? val : null;
        }
        catch
        {
            return null;
        }
    }

    internal static void SavePreferredProgramId(int programId)
    {
        try
        {
            Preferences.Set(SelectedProgramPrefKey, programId);
        }
        catch
        {
        }
    }

    internal static void ClearPreferredProgramId()
    {
        try
        {
            Preferences.Remove(SelectedProgramPrefKey);
        }
        catch
        {
        }
    }
}
