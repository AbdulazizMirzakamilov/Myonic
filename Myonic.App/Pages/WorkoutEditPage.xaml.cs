using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class WorkoutEditPage : ContentPage
{
    private readonly WorkoutEditViewModel _viewModel;
    public WorkoutEditViewModel ViewModel => _viewModel;

    public WorkoutEditPage(WorkoutEditViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _viewModel = viewModel;
    }

    protected override async void OnAppearing()
    {
        base.OnAppearing();
        try
        {
            await _viewModel.LoadExercisesAsync();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[WorkoutEditPage] OnAppearing error: {ex}");
        }
    }

    protected override async void OnDisappearing()
    {
        base.OnDisappearing();
        try
        {
            await _viewModel.SaveExistingOnLeaveAsync();
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[WorkoutEditPage] OnDisappearing error: {ex}");
        }
    }
}
