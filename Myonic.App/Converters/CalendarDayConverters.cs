using System.Globalization;
using Myonic.Core.Calendar;
using Myonic.Services;

namespace Myonic.Converters;

public static class CalendarThemeHelper
{
    public static bool IsDark()
    {
        var themeService = IPlatformApplication.Current?.Services?.GetService<IThemeService>();
        if (themeService != null)
        {
            return themeService.IsDark;
        }

        var app = Application.Current;
        if (app?.UserAppTheme == AppTheme.Dark) return true;
        if (app?.UserAppTheme == AppTheme.Light) return false;
        return app?.RequestedTheme == AppTheme.Dark;
    }

    public static Color GetThemeColor(string key, Color fallback)
    {
        if (Application.Current?.Resources.TryGetValue(key, out var val) == true && val is Color c)
        {
            return c;
        }
        return fallback;
    }
}

public class DayBgColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        return isSelected
            ? CalendarThemeHelper.GetThemeColor("KineticVolt", isDark ? Color.FromArgb("#16C7C7") : Color.FromArgb("#06474A"))
            : CalendarThemeHelper.GetThemeColor("KineticWell", isDark ? Color.FromArgb("#0B4A4D") : Color.FromArgb("#E8FAF8"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class DayTextColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        return isSelected
            ? CalendarThemeHelper.GetThemeColor("KineticVoltText", isDark ? Color.FromArgb("#042325") : Color.FromArgb("#FFFFFF"))
            : CalendarThemeHelper.GetThemeColor("KineticText", isDark ? Color.FromArgb("#F2F7F6") : Color.FromArgb("#102E2D"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class DayTextMutedColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        if (isSelected)
        {
            return CalendarThemeHelper.GetThemeColor("KineticVoltText", isDark ? Color.FromArgb("#042325") : Color.FromArgb("#FFFFFF"));
        }

        return CalendarThemeHelper.GetThemeColor("KineticTextSecondary", isDark ? Color.FromArgb("#B5C8C6") : Color.FromArgb("#5E706E"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class DayStrokeColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        var color = isSelected
            ? CalendarThemeHelper.GetThemeColor("KineticVolt", isDark ? Color.FromArgb("#16C7C7") : Color.FromArgb("#06474A"))
            : CalendarThemeHelper.GetThemeColor("KineticBorder", isDark ? Color.FromArgb("#165A5D") : Color.FromArgb("#E6ECEA"));

        return targetType == typeof(Brush) || targetType == typeof(object)
            ? new SolidColorBrush(color)
            : color;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class SwitcherBgColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        if (value is not true) return Colors.Transparent;

        bool isDark = CalendarThemeHelper.IsDark();
        return CalendarThemeHelper.GetThemeColor("KineticVolt", isDark ? Color.FromArgb("#16C7C7") : Color.FromArgb("#06474A"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class SwitcherTextColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        return isSelected
            ? CalendarThemeHelper.GetThemeColor("KineticVoltText", isDark ? Color.FromArgb("#042325") : Color.FromArgb("#FFFFFF"))
            : CalendarThemeHelper.GetThemeColor("KineticTextSecondary", isDark ? Color.FromArgb("#B5C8C6") : Color.FromArgb("#5E706E"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class DayStrokeConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        return value is true ? 1.5 : 1.0;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class DayCompletedIconColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        bool isSelected = value is true;
        bool isDark = CalendarThemeHelper.IsDark();

        if (isSelected)
        {
            return CalendarThemeHelper.GetThemeColor("KineticVoltText", isDark ? Color.FromArgb("#042325") : Color.FromArgb("#FFFFFF"));
        }

        return CalendarThemeHelper.GetThemeColor("KineticEmerald", Color.FromArgb("#27AE80"));
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class MonthDayOpacityConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        return value is true ? 1.0 : 0.35;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class IsNotNullOrEmptyConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        if (value == null) return false;
        if (value is string s) return !string.IsNullOrWhiteSpace(s);
        if (value is System.Collections.ICollection collection) return collection.Count > 0;
        if (value is System.Collections.IEnumerable enumerable)
        {
            var enumerator = enumerable.GetEnumerator();
            return enumerator.MoveNext();
        }
        return true;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}

public class StatusColorConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        Color color;
        if (value is CalendarWorkoutStatus status)
        {
            color = status switch
            {
                CalendarWorkoutStatus.Completed => CalendarThemeHelper.GetThemeColor("KineticEmerald", Color.FromArgb("#27AE80")),
                CalendarWorkoutStatus.Planned => CalendarThemeHelper.GetThemeColor("KineticAccent", Color.FromArgb("#16C7C7")),
                CalendarWorkoutStatus.Missed => CalendarThemeHelper.GetThemeColor("KineticCrimson", Color.FromArgb("#E65B5B")),
                _ => CalendarThemeHelper.GetThemeColor("KineticTextMuted", Color.FromArgb("#849391"))
            };
        }
        else
        {
            color = CalendarThemeHelper.GetThemeColor("KineticTextMuted", Color.FromArgb("#849391"));
        }

        return targetType == typeof(Brush) || targetType == typeof(object)
            ? new SolidColorBrush(color)
            : color;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture) => throw new NotImplementedException();
}
