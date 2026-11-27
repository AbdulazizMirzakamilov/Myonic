using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using CommunityToolkit.Mvvm.Messaging;
using Myonic.Core.Models;
using Myonic.Core.Repositories;
using Myonic.Pages;
using Myonic.Services;
using System.Collections.ObjectModel;

namespace Myonic.ViewModels;

public record WorkoutListItem(int Id, string Name, string DayText);

public partial class ProgramEditViewModel : ObservableObject, IQueryAttributable
{
    private readonly ITrainingProgramRepository _repository;
    private readonly IWorkoutSessionRepository _sessionRepository;
    private readonly IActiveWorkoutTracker? _activeWorkoutTracker;
    private TrainingProgram? _program;   // null = программа ещё не создана
    private bool _isStartingWorkout;

    public ProgramEditViewModel(
        ITrainingProgramRepository repository,
        IWorkoutSessionRepository sessionRepository,
        IActiveWorkoutTracker? activeWorkoutTracker = null)
    {
        _repository = repository;
        _sessionRepository = sessionRepository;
        _activeWorkoutTracker = activeWorkoutTracker;
    }

    public ObservableCollection<WorkoutListItem> Workouts { get; } = [];

    [ObservableProperty] private string _title = "Новая программа";
    [ObservableProperty] private string _name = string.Empty;
    [ObservableProperty] private string? _description;
    [ObservableProperty] private bool _isExisting;

    public async void ApplyQueryAttributes(IDictionary<string, object> query)
    {
        try
        {
            if (!query.TryGetValue("id", out var value) || !int.TryParse(value?.ToString(), out var id))
            return;

        _program = await _repository.GetProgramAsync(id);
        if (_program is null) return;

        Title = "Программа";
        Name = _program.Name;
        Description = _program.Description;
        IsExisting = true;

        await LoadWorkoutsAsync();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramEditViewModel] ApplyQueryAttributes error: {ex}");
        }
    }

    [RelayCommand]
    private async Task LoadWorkoutsAsync()
    {
        if (_program is null) return;

        var items = await _repository.GetWorkoutsAsync(_program.Id);

        Workouts.Clear();
        foreach (var w in items)
            Workouts.Add(new WorkoutListItem(w.Id, w.Name, WeekdayText(w.DefaultDayOfWeek)));
    }

    private static string WeekdayText(DayOfWeek? day) =>
        day is null ? "День не задан" : WeekdayHelper.ToText(day);

    [RelayCommand]
    private async Task SaveAsync()
    {
        if (string.IsNullOrWhiteSpace(Name))
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", "Введите название программы.", "OK");
            return;
        }

        try
        {
            if (_program is null)
            {
                // Новая программа: создаём и остаёмся на экране, чтобы добавить тренировки
                var id = await _repository.AddProgramAsync(
                    new TrainingProgram { Name = Name, Description = Description });

                _program = await _repository.GetProgramAsync(id);
                Title = "Программа";
                Name = _program!.Name;
                IsExisting = true;
            }
            else
            {
                _program.Name = Name;
                _program.Description = Description;
                await _repository.UpdateProgramAsync(_program);
                WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Programs | DataChangeKind.Schedule));
                await Shell.Current.GoToAsync("..");
            }
        }
        catch (InvalidOperationException ex)   // дубликат названия
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
        }
    }

    [RelayCommand]
    private async Task DeleteAsync()
    {
        if (_program is null) return;

        var confirmed = await Shell.Current.DisplayAlertAsync(
            "Удалить программу",
            $"Удалить «{_program.Name}»? Все тренировки в ней также будут удалены.",
            "Удалить", "Отмена");
        if (!confirmed) return;

        await _repository.DeleteProgramAsync(_program.Id);
        WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Programs | DataChangeKind.Schedule));
        await Shell.Current.GoToAsync("..");
    }

    [RelayCommand]
    private async Task AddWorkoutAsync()
    {
        if (_program is null) return;

        var defaultName = $"День {Workouts.Count + 1}";
        var workout = new ProgramWorkout
        {
            ProgramId = _program.Id,
            Name = defaultName
        };

        var id = await _repository.AddWorkoutAsync(workout);
        await Shell.Current.GoToAsync($"{nameof(WorkoutEditPage)}?id={id}");
    }

    [RelayCommand]
    private async Task OpenWorkoutAsync(WorkoutListItem item)
    {
        if (item is null) return;
        await Shell.Current.GoToAsync($"{nameof(WorkoutEditPage)}?id={item.Id}");
    }

    [RelayCommand]
    private async Task StartWorkoutAsync(WorkoutListItem item)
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
            _activeWorkoutTracker?.NotifySessionStarted(sessionId, item.Name);
            await Shell.Current.GoToAsync(
                nameof(ActiveWorkoutPage),
                new Dictionary<string, object>
                {
                    ["sessionId"] = sessionId
                });
        }
        finally
        {
            _isStartingWorkout = false;
        }
    }
}
