using System.ComponentModel;
using System.Windows.Input;
using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using Myonic.Core.Repositories;
using Myonic.Pages;

namespace Myonic.Services;

public interface IActiveWorkoutTracker : INotifyPropertyChanged
{
    bool HasActiveSession { get; }
    int? ActiveSessionId { get; }
    string Title { get; }
    string DurationText { get; }
    ICommand ResumeCommand { get; }

    Task RefreshAsync();
    void NotifySessionStarted(int sessionId, string title);
    void NotifySessionFinished();
}

public interface IHasActiveWorkoutTracker
{
    IActiveWorkoutTracker? ActiveWorkoutTracker { get; }
}

public class ActiveWorkoutTracker : ObservableObject, IActiveWorkoutTracker
{
    private readonly IWorkoutSessionRepository _sessionRepo;
    private IDispatcherTimer? _timer;
    private DateTime? _startedAt;

    private bool _hasActiveSession;
    public bool HasActiveSession
    {
        get => _hasActiveSession;
        private set => SetProperty(ref _hasActiveSession, value);
    }

    private int? _activeSessionId;
    public int? ActiveSessionId
    {
        get => _activeSessionId;
        private set => SetProperty(ref _activeSessionId, value);
    }

    private string _title = string.Empty;
    public string Title
    {
        get => _title;
        private set => SetProperty(ref _title, value);
    }

    private string _durationText = "00:00";
    public string DurationText
    {
        get => _durationText;
        private set => SetProperty(ref _durationText, value);
    }

    public ICommand ResumeCommand { get; }

    public ActiveWorkoutTracker(IWorkoutSessionRepository sessionRepo)
    {
        _sessionRepo = sessionRepo;
        ResumeCommand = new AsyncRelayCommand(async () =>
        {
            try
            {
                if (ActiveSessionId.HasValue)
                {
                    await Shell.Current.GoToAsync($"{nameof(ActiveWorkoutPage)}?sessionId={ActiveSessionId.Value}");
                }
            }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutTracker] Resume navigation error: {ex}");
            }
        });
    }

    public async Task RefreshAsync()
    {
        try
        {
            var active = await _sessionRepo.GetActiveSessionSummaryAsync();
            MainThread.BeginInvokeOnMainThread(() =>
            {
                if (active != null)
                {
                    ApplyStartedStateOnMainThread(active.Id, active.Title, active.StartedAt);
                }
                else
                {
                    ApplyFinishedStateOnMainThread();
                }
            });
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ActiveWorkoutTracker] RefreshAsync error: {ex}");
        }
    }

    public void NotifySessionStarted(int sessionId, string title)
    {
        var startedAt = DateTime.UtcNow;
        MainThread.BeginInvokeOnMainThread(() => ApplyStartedStateOnMainThread(sessionId, title, startedAt));
    }

    public void NotifySessionFinished()
    {
        MainThread.BeginInvokeOnMainThread(ApplyFinishedStateOnMainThread);
    }

    private void ApplyStartedStateOnMainThread(int sessionId, string title, DateTime startedAt)
    {
        _startedAt = startedAt;
        ActiveSessionId = sessionId;
        Title = title;
        HasActiveSession = true;
        UpdateDuration();

        if (_timer == null)
        {
            var dispatcher = Application.Current?.Dispatcher ?? Dispatcher.GetForCurrentThread();
            if (dispatcher != null)
            {
                _timer = dispatcher.CreateTimer();
                _timer.Interval = TimeSpan.FromSeconds(1);
                _timer.Tick += (s, e) => UpdateDuration();
                _timer.Start();
            }
        }
    }

    private void ApplyFinishedStateOnMainThread()
    {
        if (_timer != null)
        {
            _timer.Stop();
            _timer = null;
        }

        HasActiveSession = false;
        ActiveSessionId = null;
        Title = string.Empty;
        DurationText = "00:00";
        _startedAt = null;
    }

    private void UpdateDuration()
    {
        if (!_startedAt.HasValue) return;

        var elapsed = DateTime.UtcNow - _startedAt.Value;
        if (elapsed < TimeSpan.Zero) elapsed = TimeSpan.Zero;

        DurationText = (int)elapsed.TotalHours > 0
            ? elapsed.ToString(@"hh\:mm\:ss")
            : elapsed.ToString(@"mm\:ss");
    }
}
