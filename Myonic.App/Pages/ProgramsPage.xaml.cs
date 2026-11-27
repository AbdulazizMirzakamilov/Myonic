using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class ProgramsPage : ContentPage
{
    private readonly ProgramsViewModel _viewModel;
    public ProgramsViewModel ViewModel => _viewModel;

    public ProgramsPage(ProgramsViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _viewModel = viewModel;
    }

    protected override async void OnAppearing()
    {
        base.OnAppearing();
        try
        {
            await _viewModel.LoadCommand.ExecuteAsync(null);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramsPage] OnAppearing error: {ex}");
        }
    }

    private async void OnEditProgramClicked(object? sender, EventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: ProgramCardItem program })
            {
                await _viewModel.EditProgramCommand.ExecuteAsync(program);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramsPage] OnEditProgramClicked error: {ex}");
        }
    }

    private async void OnAddWorkoutClicked(object? sender, EventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: ProgramCardItem program })
            {
                await _viewModel.AddWorkoutToProgramCommand.ExecuteAsync(program);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramsPage] OnAddWorkoutClicked error: {ex}");
        }
    }

    private async void OnWorkoutRowTapped(object? sender, TappedEventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: WorkoutDayCardItem item })
            {
                await _viewModel.OpenWorkoutCommand.ExecuteAsync(item);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramsPage] OnWorkoutRowTapped error: {ex}");
        }
    }

    private async void OnStartWorkoutClicked(object? sender, EventArgs e)
    {
        try
        {
            if (sender is VisualElement { BindingContext: WorkoutDayCardItem item })
            {
                await _viewModel.StartWorkoutCommand.ExecuteAsync(item);
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramsPage] OnStartWorkoutClicked error: {ex}");
        }
    }
}
