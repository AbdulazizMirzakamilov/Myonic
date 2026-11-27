using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class GoalsPage : ContentPage
{
    private readonly GoalsViewModel _vm;
    public GoalsViewModel ViewModel => _vm;

    public GoalsPage(GoalsViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _vm = viewModel;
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
            await _vm.LoadAsync();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[GoalsPage] OnAppearing error: {ex}");
        }
    }
}
