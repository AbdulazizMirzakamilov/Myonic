using System.Globalization;
using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using Myonic.Core.Models;
using Myonic.Core.Repositories;
using Myonic.Pages;
using Myonic.Services;

namespace Myonic.ViewModels;

public partial class ProgressViewModel : ObservableObject, IHasActiveWorkoutTracker
{
    private readonly IWorkoutSessionRepository _sessionRepo;
    private readonly IPersonalRecordRepository _prRepo;
    private readonly IBodyMeasurementRepository _bodyMeasurementRepo;
    private readonly IGoalRepository _goalRepo;

    public IActiveWorkoutTracker ActiveWorkoutTracker { get; }

    public ProgressViewModel(
        IWorkoutSessionRepository sessionRepo,
        IPersonalRecordRepository prRepo,
        IBodyMeasurementRepository bodyMeasurementRepo,
        IGoalRepository goalRepo,
        IActiveWorkoutTracker? activeWorkoutTracker = null)
    {
        _sessionRepo = sessionRepo;
        _prRepo = prRepo;
        _bodyMeasurementRepo = bodyMeasurementRepo;
        _goalRepo = goalRepo;
        ActiveWorkoutTracker = activeWorkoutTracker ?? new ActiveWorkoutTracker(sessionRepo);
    }

    [ObservableProperty]
    private int _completedWorkoutsCount;

    [ObservableProperty]
    private int _personalRecordsCount;

    [ObservableProperty]
    private int _activeGoalsCount;

    [ObservableProperty]
    private string _workoutsBadgeText = "0 трен. ›";

    [ObservableProperty]
    private string _recordsBadgeText = "0 PR ›";

    [ObservableProperty]
    private string _goalsLinkText = "Все цели ›";

    [ObservableProperty]
    private string _latestWeightText = "–";

    [ObservableProperty]
    private string? _weightDeltaText;

    [ObservableProperty]
    private bool _hasWeightData;

    [ObservableProperty]
    private string _weightDateText = "";

    [ObservableProperty]
    private bool _hasTopGoal;

    [ObservableProperty]
    private bool _hasNoTopGoal = true;

    [ObservableProperty]
    private string _topGoalTitle = "";

    [ObservableProperty]
    private string _topGoalProgressText = "";

    [ObservableProperty]
    private double _topGoalFraction;

    [ObservableProperty]
    private bool _isLoading;

    [RelayCommand]
    public async Task LoadAsync()
    {
        await ActiveWorkoutTracker.RefreshAsync();
        IsLoading = true;
        try
        {
            var completedCountTask = _sessionRepo.GetCompletedSessionsCountAsync();
            var prsCountTask = _prRepo.GetCountAsync();
            var latestMeasurementTask = _bodyMeasurementRepo.GetLatestAsync();
            var allGoalsTask = _goalRepo.GetAllGoalsAsync();

            await Task.WhenAll(completedCountTask, prsCountTask, latestMeasurementTask, allGoalsTask);

            CompletedWorkoutsCount = await completedCountTask;
            PersonalRecordsCount = await prsCountTask;
            WorkoutsBadgeText = $"{CompletedWorkoutsCount} трен. ›";
            RecordsBadgeText = $"{PersonalRecordsCount} PR ›";

            var latest = await latestMeasurementTask;
            if (latest != null && latest.WeightKg > 0)
            {
                HasWeightData = true;
                LatestWeightText = $"{latest.WeightKg:F1} кг";
                WeightDateText = latest.Date.ToString("d MMMM", new CultureInfo("ru-RU"));

                var trend = await _bodyMeasurementRepo.GetWeightTrendStatsAsync(30);
                if (trend.MeasurementsCount > 1)
                {
                    var s = trend.DeltaKg >= 0 ? "+" : "";
                    WeightDeltaText = $"{s}{trend.DeltaKg:F1} кг (30 дн)";
                }
                else
                {
                    WeightDeltaText = null;
                }
            }
            else
            {
                HasWeightData = false;
                LatestWeightText = "–";
                WeightDeltaText = null;
                WeightDateText = "";
            }

            var allGoals = await allGoalsTask;
            var activeGoals = allGoals
                .Where(g => g.Status == GoalStatus.Active && !g.IsTargetMet)
                .ToList();

            ActiveGoalsCount = activeGoals.Count;
            GoalsLinkText = activeGoals.Count > 0
                ? $"Все цели ({activeGoals.Count}) ›"
                : "Все цели ›";

            if (activeGoals.Count > 0)
            {
                var top = activeGoals[0];
                HasTopGoal = true;
                HasNoTopGoal = false;
                TopGoalTitle = top.Title;
                TopGoalFraction = top.ProgressFraction;
                TopGoalProgressText = $"{top.ProgressPercent}% ({top.CurrentValue:F1} / {top.TargetValue:F1})";
            }
            else
            {
                HasTopGoal = false;
                HasNoTopGoal = true;
                TopGoalTitle = "";
                TopGoalProgressText = "";
                TopGoalFraction = 0;
            }
        }
        finally
        {
            IsLoading = false;
        }
    }

    [RelayCommand]
    public Task OpenWorkoutHistoryAsync() => Shell.Current.GoToAsync(nameof(WorkoutHistoryPage));

    [RelayCommand]
    public Task OpenPersonalRecordsAsync() => Shell.Current.GoToAsync(nameof(PersonalRecordsPage));

    [RelayCommand]
    public Task OpenBodyMeasurementsAsync() => Shell.Current.GoToAsync(nameof(BodyMeasurementsPage));

    [RelayCommand]
    public Task QuickAddWeightAsync() => Shell.Current.GoToAsync(nameof(BodyMeasurementEditPage));

    [RelayCommand]
    public Task OpenGoalsAsync() => Shell.Current.GoToAsync(nameof(GoalsPage));

    [RelayCommand]
    public Task QuickAddGoalAsync() => Shell.Current.GoToAsync(nameof(GoalEditPage));
}
