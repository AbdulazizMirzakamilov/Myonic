using System.Collections.ObjectModel;
using System.Globalization;
using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using CommunityToolkit.Mvvm.Messaging;
using Myonic.Core.Models;
using Myonic.Core.Repositories;
using Myonic.Core.Validation;
using Myonic.Pages;
using Myonic.Services;

namespace Myonic.ViewModels;

public partial class SetEntryItem : ObservableObject
{
    public int Id { get; init; }

    [ObservableProperty]
    [NotifyPropertyChangedFor(nameof(SummaryText))]
    private int _setNumber;

    public double Weight { get; init; }
    public int Reps { get; init; }
    public double? Rpe { get; init; }
    public bool IsPr { get; init; }
    public string? PrBadgeText { get; init; }

    public string SummaryText
    {
        get
        {
            var text = $"Сет {SetNumber}: {Weight:0.##} кг × {Reps}";
            if (Rpe.HasValue)
                text += $" @ {Rpe.Value:0.#}";
            return text;
        }
    }
}

public partial class ActiveExerciseViewModel : ObservableObject
{
    private readonly IWorkoutSessionRepository _repository;
    private readonly IPersonalRecordRepository _prRepository;
    private readonly IHapticService _hapticService;

    public int WorkoutExerciseId { get; init; }
    public int ExerciseId { get; init; }
    public int Order { get; init; }
    public string ExerciseName { get; init; } = string.Empty;
    public string PlanText { get; init; } = string.Empty;

    public ObservableCollection<SetEntryItem> Sets { get; } = [];

    [ObservableProperty]
    private string _nextWeightText = string.Empty;

    [ObservableProperty]
    private string _nextRepsText = string.Empty;

    [ObservableProperty]
    private string _nextRpeText = string.Empty;

    public ActiveExerciseViewModel(
        IWorkoutSessionRepository repository,
        IPersonalRecordRepository prRepository,
        SessionExerciseDetail detail,
        IHapticService? hapticService = null)
    {
        _repository = repository;
        _prRepository = prRepository;
        _hapticService = hapticService ?? new HapticService();
        WorkoutExerciseId = detail.WorkoutExerciseId;
        ExerciseId = detail.ExerciseId;
        Order = detail.Order;
        ExerciseName = detail.ExerciseName;
        PlanText = detail.PlanText;

        // Prefill default next weight and reps from plan
        if (detail.PlannedWeight.HasValue && detail.PlannedWeight.Value > 0)
            NextWeightText = detail.PlannedWeight.Value.ToString("0.##", CultureInfo.InvariantCulture);

        if (detail.PlannedReps.HasValue && detail.PlannedReps.Value > 0)
            NextRepsText = detail.PlannedReps.Value.ToString();

        if (detail.PlannedRpe.HasValue)
            NextRpeText = detail.PlannedRpe.Value.ToString("0.#", CultureInfo.InvariantCulture);

        foreach (var s in detail.Sets)
        {
            Sets.Add(new SetEntryItem
            {
                Id = s.Id,
                SetNumber = s.SetNumber,
                Weight = s.Weight,
                Reps = s.Reps,
                Rpe = s.Rpe
            });
        }
    }

    [RelayCommand]
    public async Task AddSetAsync()
    {
        var cleanWeight = (NextWeightText ?? string.Empty).Replace(',', '.').Trim();
        if (!double.TryParse(cleanWeight, NumberStyles.Float, CultureInfo.InvariantCulture, out var weight) || weight < 0)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", "Введите корректный вес подхода (>= 0).", "OK");
            return;
        }

        var cleanReps = (NextRepsText ?? string.Empty).Trim();
        if (!int.TryParse(cleanReps, out var reps) || reps <= 0)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", "Введите количество повторений (> 0).", "OK");
            return;
        }

        double? rpe = null;
        if (!string.IsNullOrWhiteSpace(NextRpeText))
        {
            var cleanRpe = NextRpeText.Replace(',', '.').Trim();
            if (!double.TryParse(cleanRpe, NumberStyles.Float, CultureInfo.InvariantCulture, out var parsedRpe) ||
                !ProgramExerciseValidator.IsValidRpeValue(parsedRpe))
            {
                await Shell.Current.DisplayAlertAsync("Ошибка", "RPE должен быть от 5.5 до 10 с шагом 0.5 (например, 7.5 или 8).", "OK");
                return;
            }
            rpe = parsedRpe;
        }

        try
        {
            var created = await _repository.AddSetAsync(WorkoutExerciseId, weight, reps, rpe);

            var newPrs = await _prRepository.CheckAndRecordNewPrsAsync(WorkoutExerciseId, created.Id, weight, reps);
            var isPr = newPrs.Count > 0;
            var showPrBadges = Preferences.Get("show_pr_badges", true);
            var prBadge = (isPr && showPrBadges) ? string.Join(", ", newPrs.Select(p => p.TypeDisplayName)) : null;

            Sets.Add(new SetEntryItem
            {
                Id = created.Id,
                SetNumber = created.SetNumber,
                Weight = created.Weight,
                Reps = created.Reps,
                Rpe = created.Rpe,
                IsPr = isPr && showPrBadges,
                PrBadgeText = prBadge
            });

            // Keep weight and reps for the next set, clear RPE
            NextRpeText = string.Empty;

            _hapticService.TriggerClick();

            if (isPr && showPrBadges)
            {
                _hapticService.TriggerSuccess();
                await Shell.Current.DisplayAlertAsync(
                    "Новый личный рекорд",
                    $"{ExerciseName}: {weight} кг × {reps}\n({string.Join(", ", newPrs.Select(p => p.TypeDisplayName))})",
                    "OK");
            }
        }
        catch (Exception ex)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
        }
    }

    [RelayCommand]
    public async Task DeleteSetAsync(SetEntryItem item)
    {
        if (item == null) return;
        var confirm = await Shell.Current.DisplayAlertAsync("Удаление", $"Удалить подход №{item.SetNumber}?", "Да", "Нет");
        if (!confirm) return;

        try
        {
            await _repository.DeleteSetAsync(item.Id);
            Sets.Remove(item);
            _hapticService.TriggerClick();

            // Re-index remaining set numbers locally
            for (int i = 0; i < Sets.Count; i++)
            {
                Sets[i].SetNumber = i + 1;
            }
        }
        catch (Exception ex)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
        }
    }

    [RelayCommand]
    public async Task ViewHistoryAsync()
    {
        if (ExerciseId > 0)
            await Shell.Current.GoToAsync($"{nameof(ExerciseDetailPage)}?id={ExerciseId}");
    }
}

public partial class ActiveWorkoutViewModel : ObservableObject, IQueryAttributable, IDisposable
{
    private readonly IWorkoutSessionRepository _repository;
    private readonly IPersonalRecordRepository _prRepository;
    private readonly IServiceProvider _serviceProvider;
    private readonly IActiveWorkoutTracker _activeWorkoutTracker;
    private readonly IHapticService _hapticService;
    private IDispatcherTimer? _timer;
    private DateTime _startedAt;
    private int _sessionId;
    private bool _isEndingSession;

    [ObservableProperty]
    private string _title = "Тренировка";

    [ObservableProperty]
    private string _durationText = "00:00:00";

    public ObservableCollection<ActiveExerciseViewModel> Exercises { get; } = [];

    public ActiveWorkoutViewModel(
        IWorkoutSessionRepository repository,
        IPersonalRecordRepository prRepository,
        IServiceProvider serviceProvider,
        IActiveWorkoutTracker? activeWorkoutTracker = null,
        IHapticService? hapticService = null)
    {
        _repository = repository;
        _prRepository = prRepository;
        _serviceProvider = serviceProvider;
        _activeWorkoutTracker = activeWorkoutTracker ?? serviceProvider.GetService<IActiveWorkoutTracker>() ?? new ActiveWorkoutTracker(repository);
        _hapticService = hapticService ?? serviceProvider.GetService<IHapticService>() ?? new HapticService();
    }

    public async void ApplyQueryAttributes(IDictionary<string, object> query)
    {
        try
        {
            if (!query.TryGetValue("sessionId", out var sIdObj) || !int.TryParse(sIdObj?.ToString(), out var sId) || sId <= 0)
            return;

        _sessionId = sId;
        await LoadSessionAsync();
        StartTimer();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutViewModel] ApplyQueryAttributes error: {ex}");
        }
    }

    public async Task LoadSessionAsync()
    {
        var detail = await _repository.GetSessionDetailAsync(_sessionId);
        if (detail == null) return;

        Title = detail.Title;
        _startedAt = detail.StartedAt;

        Exercises.Clear();
        foreach (var ex in detail.Exercises)
        {
            Exercises.Add(new ActiveExerciseViewModel(_repository, _prRepository, ex, _hapticService));
        }

        UpdateDuration();
    }

    public void StartTimer()
    {
        _timer?.Stop();
        if (_sessionId <= 0) return;
        if (Application.Current != null)
        {
            _timer = Application.Current.Dispatcher.CreateTimer();
            _timer.Interval = TimeSpan.FromSeconds(1);
            _timer.Tick += (s, e) => UpdateDuration();
            _timer.Start();
        }
    }

    public void StopTimer()
    {
        _timer?.Stop();
        _timer = null;
    }

    public void Dispose()
    {
        StopTimer();
    }

    private void UpdateDuration()
    {
        var elapsed = DateTime.UtcNow - _startedAt;
        if (elapsed < TimeSpan.Zero) elapsed = TimeSpan.Zero;
        DurationText = elapsed.ToString(@"hh\:mm\:ss");
    }

    [RelayCommand]
    public async Task AddExerciseAsync()
    {
        if (_sessionId <= 0) return;

        var picker = _serviceProvider.GetRequiredService<ExercisePickerPage>();
        var vm = (ExercisePickerViewModel)picker.BindingContext;
        vm.ExerciseSelectedAsync = async exercise =>
        {
            try
            {
                var detail = await _repository.AddExerciseToSessionAsync(_sessionId, exercise.Id);
                Exercises.Add(new ActiveExerciseViewModel(_repository, _prRepository, detail, _hapticService));
            }
            catch (Exception ex)
            {
                await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
            }
        };

        await Shell.Current.Navigation.PushModalAsync(picker);
    }

    [RelayCommand]
    public async Task RemoveExerciseAsync(ActiveExerciseViewModel item)
    {
        if (item == null) return;
        var confirm = await Shell.Current.DisplayAlertAsync(
            "Удаление упражнения",
            $"Удалить упражнение «{item.ExerciseName}» из текущей тренировки?",
            "Да", "Нет");
        if (!confirm) return;

        try
        {
            await _repository.DeleteExerciseFromSessionAsync(item.WorkoutExerciseId);
            Exercises.Remove(item);
        }
        catch (Exception ex)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
        }
    }

    [RelayCommand]
    public async Task FinishSessionAsync()
    {
        if (_isEndingSession || _sessionId <= 0) return;
        _isEndingSession = true;
        try
        {
            var totalSets = Exercises.Sum(e => e.Sets.Count);

            var confirm = await Shell.Current.DisplayAlertAsync(
                "Завершение тренировки",
                $"Завершить тренировку?\nВыполнено подходов: {totalSets}\nВремя: {DurationText}",
                "Завершить", "Продолжить");

            if (!confirm) return;

            StopTimer();
            var finishedSessionId = _sessionId;
            await _repository.FinishSessionAsync(finishedSessionId);
            _ = SyncRemindersSafeAsync();

            _activeWorkoutTracker.NotifySessionFinished();
            WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Workouts | DataChangeKind.Schedule));
            _hapticService.TriggerSuccess();

            if (Shell.Current.Navigation.NavigationStack.Count > 1)
            {
                await Shell.Current.GoToAsync($"../{nameof(WorkoutSessionDetailPage)}?sessionId={finishedSessionId}");
            }
            else
            {
                await Shell.Current.GoToAsync($"{nameof(WorkoutSessionDetailPage)}?sessionId={finishedSessionId}");
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutViewModel] FinishSessionAsync error: {ex}");
            await Shell.Current.DisplayAlertAsync("Ошибка", $"Не удалось завершить тренировку: {ex.Message}", "OK");
        }
        finally
        {
            _isEndingSession = false;
        }
    }

    [RelayCommand]
    public async Task DiscardSessionAsync()
    {
        if (_isEndingSession || _sessionId <= 0) return;
        _isEndingSession = true;
        try
        {
            var confirm = await Shell.Current.DisplayAlertAsync(
                "Отмена тренировки",
                "Вы уверены, что хотите отменить тренировку? Все записанные подходы будут удалены.",
                "Отменить тренировку", "Вернуться");

            if (!confirm) return;

            StopTimer();
            await _repository.DiscardSessionAsync(_sessionId);
            _ = SyncRemindersSafeAsync();

            _activeWorkoutTracker.NotifySessionFinished();
            WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Workouts | DataChangeKind.Schedule));

            if (Shell.Current.Navigation.NavigationStack.Count > 1)
            {
                await Shell.Current.GoToAsync("..");
            }
            else
            {
                await Shell.Current.GoToAsync("//SchedulePage");
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutViewModel] DiscardSessionAsync error: {ex}");
            await Shell.Current.DisplayAlertAsync("Ошибка", $"Не удалось отменить тренировку: {ex.Message}", "OK");
        }
        finally
        {
            _isEndingSession = false;
        }
    }

    private async Task SyncRemindersSafeAsync()
    {
        try
        {
            var notifService = _serviceProvider.GetService<Myonic.Core.Services.INotificationService>();
            if (notifService != null)
            {
                await notifService.SyncScheduledRemindersAsync();
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutViewModel] SyncRemindersSafeAsync error: {ex}");
        }
    }
}
