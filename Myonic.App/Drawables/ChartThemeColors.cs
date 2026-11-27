using Microsoft.Maui.Graphics;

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
            var app = Application.Current;
            if (app == null) return true;
            if (app.UserAppTheme != AppTheme.Unspecified)
                return app.UserAppTheme == AppTheme.Dark;
            return app.RequestedTheme != AppTheme.Light;
        }
    }
}
