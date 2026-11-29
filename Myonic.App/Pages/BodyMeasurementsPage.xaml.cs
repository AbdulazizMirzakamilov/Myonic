using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class BodyMeasurementsPage : ContentPage
{
    private readonly BodyMeasurementsViewModel _vm;
    public BodyMeasurementsViewModel ViewModel => _vm;

    public BodyMeasurementsPage(BodyMeasurementsViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _vm = viewModel;
        _vm.RequestChartRedraw += () =>
        {
            MainThread.BeginInvokeOnMainThread(() => ChartView?.Invalidate());
        };
    }

    protected override async void OnAppearing()
    {
        base.OnAppearing();
        try
        {
            if (_vm.ActiveWorkoutTracker != null)
            {
                await _vm.ActiveWorkoutTracker.RefreshAsync();
            }
            _vm.NotifyThemeChanged();
            await _vm.LoadAsync();
            ChartView?.Invalidate();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[BodyMeasurementsPage] OnAppearing error: {ex}");
        }
    }
}
