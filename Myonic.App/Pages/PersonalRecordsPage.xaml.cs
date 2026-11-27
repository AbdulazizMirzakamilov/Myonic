using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class PersonalRecordsPage : ContentPage
{
    private readonly PersonalRecordsViewModel _viewModel;
    public PersonalRecordsViewModel ViewModel => _viewModel;

    public PersonalRecordsPage(PersonalRecordsViewModel viewModel)
    {
        InitializeComponent();
        _viewModel = viewModel;
        BindingContext = viewModel;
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
            System.Diagnostics.Debug.WriteLine($"[PersonalRecordsPage] OnAppearing error: {ex}");
        }
    }
}
