using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using CommunityToolkit.Mvvm.Messaging;
using Myonic.Core.Models;
using Myonic.Core.Repositories;
using Myonic.Services;

namespace Myonic.ViewModels;

public partial class ProgramEditViewModel : ObservableObject, IQueryAttributable
{
    private readonly ITrainingProgramRepository _repository;
    private TrainingProgram? _program;

    public ProgramEditViewModel(ITrainingProgramRepository repository)
    {
        _repository = repository;
    }

    [ObservableProperty] private string _title = "Новая программа";
    [ObservableProperty] private string _saveButtonText = "Создать программу";
    [ObservableProperty] private string _name = string.Empty;
    [ObservableProperty] private string? _description;
    [ObservableProperty] private bool _isExisting;

    public async void ApplyQueryAttributes(IDictionary<string, object> query)
    {
        try
        {
            if (!query.TryGetValue("id", out var value) || !int.TryParse(value?.ToString(), out var id))
                return;

            _program = await _repository.GetProgramAsync(id);
            if (_program is null) return;

            Title = "Редактировать программу";
            SaveButtonText = "Сохранить";
            Name = _program.Name;
            Description = _program.Description;
            IsExisting = true;
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ProgramEditViewModel] ApplyQueryAttributes error: {ex}");
        }
    }

    [RelayCommand]
    private async Task SaveAsync()
    {
        if (string.IsNullOrWhiteSpace(Name))
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", "Введите название программы.", "OK");
            return;
        }

        try
        {
            if (_program is null)
            {
                var id = await _repository.AddProgramAsync(
                    new TrainingProgram { Name = Name, Description = Description });

                ProgramsViewModel.SavePreferredProgramId(id);
            }
            else
            {
                _program.Name = Name;
                _program.Description = Description;
                await _repository.UpdateProgramAsync(_program);
                ProgramsViewModel.SavePreferredProgramId(_program.Id);
            }

            WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Programs | DataChangeKind.Schedule));
            await Shell.Current.GoToAsync("..");
        }
        catch (InvalidOperationException ex)
        {
            await Shell.Current.DisplayAlertAsync("Ошибка", ex.Message, "OK");
        }
    }

    [RelayCommand]
    private async Task DeleteAsync()
    {
        if (_program is null) return;

        var confirmed = await Shell.Current.DisplayAlertAsync(
            "Удалить программу",
            $"Удалить «{_program.Name}»? Все тренировочные дни в ней будут удалены, история тренировок сохранится.",
            "Удалить", "Отмена");
        if (!confirmed) return;

        await _repository.DeleteProgramAsync(_program.Id);
        ProgramsViewModel.ClearPreferredProgramId();
        WeakReferenceMessenger.Default.Send(new DataChangedMessage(DataChangeKind.Programs | DataChangeKind.Schedule));
        await Shell.Current.GoToAsync("..");
    }
}
