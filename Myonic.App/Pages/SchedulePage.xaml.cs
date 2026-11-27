using Myonic.Core.Calendar;
using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class SchedulePage : ContentPage
{
    private readonly ScheduleViewModel _viewModel;
    public ScheduleViewModel ViewModel => _viewModel;

    public SchedulePage(ScheduleViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _viewModel = viewModel;
    }

    protected override async void OnAppearing()
    {
        base.OnAppearing();
        try
        {
            _viewModel.NotifyAllThemeElements();
            await _viewModel.RefreshCalendarAsync();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[SchedulePage] OnAppearing error: {ex}");
        }
    }

    private async void OnDayTapped(object? sender, TappedEventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: CalendarDayItem dayItem })
            {
                await _viewModel.SelectDayAsync(dayItem);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[SchedulePage] OnDayTapped error: {ex}");
        }
    }

    // NOTE: Swipe gestures were removed to ensure maximum performance, responsiveness,
    // and seamless vertical scrolling across mobile devices and desktop.
    // If swipe-based navigation is desired in the future, gestures can be re-attached
    // to CalendarOuterCard calling _viewModel.NextPeriodAsync() / PreviousPeriodAsync().
}
