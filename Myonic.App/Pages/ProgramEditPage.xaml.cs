using Myonic.ViewModels;

namespace Myonic.Pages;

public partial class ProgramEditPage : ContentPage
{
    public ProgramEditPage(ProgramEditViewModel viewModel)
    {
        InitializeComponent();
        BindingContext = viewModel;
    }
}
