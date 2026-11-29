using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class ExercisesPage : ContentPage
{
    private readonly ExercisesViewModel _viewModel;
    public ExercisesViewModel ViewModel => _viewModel;

    public ExercisesPage(ExercisesViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = _viewModel = viewModel;
    }

    // Обновляем список при каждом возврате на экран (после добавления/правки)
    protected override async void OnAppearing()
    {
        base.OnAppearing();
        try
        {
            if (_viewModel.ActiveWorkoutTracker != null)
            {
                await _viewModel.ActiveWorkoutTracker.RefreshAsync();
            }
            _viewModel.NotifyThemeChanged();
            await _viewModel.LoadCommand.ExecuteAsync(null);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ExercisesPage] OnAppearing error: {ex}");
        }
    }
}