using Myonic.Core.Models;

namespace Myonic.Core.Services;

public interface IAiSettingsService
{
    AiProviderType Provider { get; set; }
    Task<string?> GetApiKeyAsync();
    Task SaveApiKeyAsync(string? apiKey);
    string GetSelectedModel();
    void SaveSelectedModel(string modelName);
    string GetBaseUrl();
    void SaveBaseUrl(string baseUrl);
    Task<bool> IsConfiguredAsync();
    IReadOnlyList<string> GetModelsForProvider(AiProviderType provider);
}
