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

    private async void OnDayChipTapped(object? sender, TappedEventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: WeekdayChipItem chip })
            {
                await _viewModel.SelectDayCommand.ExecuteAsync(chip);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[WorkoutEditPage] OnDayChipTapped error: {ex}");
        }
    }

    private async void OnOpenExerciseTapped(object? sender, TappedEventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: PlannedExerciseItem item })
            {
                await _viewModel.OpenExerciseCommand.ExecuteAsync(item);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[WorkoutEditPage] OnOpenExerciseTapped error: {ex}");
        }
    }

    private async void OnExerciseActionsClicked(object? sender, EventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: PlannedExerciseItem item })
            {
                await _viewModel.ShowExerciseActionsCommand.ExecuteAsync(item);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[WorkoutEditPage] OnExerciseActionsClicked error: {ex}");
        }
    }
}
