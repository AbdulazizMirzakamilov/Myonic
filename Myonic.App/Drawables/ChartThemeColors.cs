using Microsoft.Maui.Graphics;
using Myonic.Services;

namespace Myonic.Drawables;

internal static class ChartThemeColors
{
    public static Color GetColor(string resourceKey, Color fallback)
    {
        if (Application.Current?.Resources.TryGetValue(resourceKey, out var value) == true && value is Color color)
            return color;

        return fallback;
    }

    public static bool IsDarkTheme
    {
        get
        {
            var themeService = IPlatformApplication.Current?.Services?.GetService<IThemeService>();
            if (themeService != null)
                return themeService.IsDark;

            var app = Application.Current;
            if (app == null) return false;
            if (app.UserAppTheme != AppTheme.Unspecified)
                return app.UserAppTheme == AppTheme.Dark;
            return app.RequestedTheme == AppTheme.Dark;
        }
    }
}
