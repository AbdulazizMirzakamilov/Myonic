#if ANDROID
using Android.Content;
using Android.Content.Res;
using Android.Graphics.Drawables;
using Android.OS;
using Android.Util;
using Android.Views;
using Google.Android.Material.BottomNavigation;
using Microsoft.Maui.Controls.Handlers.Compatibility;
using Microsoft.Maui.Controls.Platform.Compatibility;
using Myonic.Services;

namespace Myonic.Platforms.Android;

public class CustomShellRenderer : ShellRenderer
{
    public CustomShellRenderer(Context context) : base(context)
    {
    }

    protected override IShellBottomNavViewAppearanceTracker CreateBottomNavViewAppearanceTracker(ShellItem shellItem)
    {
        return new CustomBottomNavViewAppearanceTracker(this, shellItem);
    }
}

public class CustomBottomNavViewAppearanceTracker : ShellBottomNavViewAppearanceTracker
{
    private BottomNavigationView? _bottomView;
    private readonly IThemeService? _themeService;
    private readonly Action<bool>? _themeChangedHandler;

    public CustomBottomNavViewAppearanceTracker(IShellContext shellContext, ShellItem shellItem)
        : base(shellContext, shellItem)
    {
        // Listen to dynamic theme changes
        _themeService = IPlatformApplication.Current?.Services.GetService<IThemeService>();
        if (_themeService != null)
        {
            _themeChangedHandler = isDark =>
            {
                if (_bottomView != null && _bottomView.IsAttachedToWindow)
                {
                    _bottomView.Post(() => ApplyThemeColors(_bottomView, isDark));
                }
            };
            _themeService.ThemeChanged += _themeChangedHandler;
        }
    }

    public override void SetAppearance(BottomNavigationView bottomView, IShellAppearanceElement appearance)
    {
        base.SetAppearance(bottomView, appearance);
        _bottomView = bottomView;

        var density = bottomView.Context?.Resources?.DisplayMetrics?.Density ?? 1.0f;

        // 1. Force labeled mode (all 5 icons and titles always visible simultaneously)
        bottomView.LabelVisibilityMode = LabelVisibilityMode.LabelVisibilityLabeled;

        // 2. Custom Typography: 10.5sp ensures labels (like "ПРОФИЛЬ", "ТРЕНИНГ") NEVER truncate
        bottomView.ItemTextAppearanceActive = Resource.Style.BottomNavTextActive;
        bottomView.ItemTextAppearanceInactive = Resource.Style.BottomNavTextInactive;

        // 3. Floating Margins & Elevation
        if (bottomView.LayoutParameters is ViewGroup.MarginLayoutParams lp)
        {
            int marginH = (int)(10 * density);
            int marginB = (int)(10 * density);
            lp.SetMargins(marginH, 0, marginH, marginB);
            lp.Height = (int)(64 * density);
            bottomView.LayoutParameters = lp;
        }

        bottomView.Elevation = 14 * density;

        // Reset child subpages when active tab is re-selected
        bottomView.ItemReselected -= OnBottomViewItemReselected;
        bottomView.ItemReselected += OnBottomViewItemReselected;

        // 4. Apply colors according to current theme
        bool isDark = _themeService != null
            ? _themeService.IsDark
            : (Application.Current?.RequestedTheme != AppTheme.Light);
        ApplyThemeColors(bottomView, isDark);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            if (_themeService != null && _themeChangedHandler != null)
            {
                _themeService.ThemeChanged -= _themeChangedHandler;
            }

            if (_bottomView != null)
            {
                _bottomView.ItemReselected -= OnBottomViewItemReselected;
                _bottomView = null;
            }
        }
        base.Dispose(disposing);
    }

    private static void ApplyThemeColors(BottomNavigationView bottomView, bool isDark)
    {
        var density = bottomView.Context?.Resources?.DisplayMetrics?.Density ?? 1.0f;

        var activeHex = isDark ? "#CCFF00" : "#65A30D";
        var inactiveHex = isDark ? "#94A3B8" : "#64748B";
        var bgHex = isDark ? "#171A21" : "#FFFFFF";
        var borderHex = isDark ? "#2A313E" : "#CBD5E1";
        var indicatorHex = isDark ? "#24CCFF00" : "#2465A30D";
        var rippleHex = isDark ? "#33CCFF00" : "#2265A30D";

        var canvasHex = isDark ? "#0F1115" : "#F1F5F9";
        var canvasColor = global::Android.Graphics.Color.ParseColor(canvasHex);

        // Synchronize parent background containers so floating dock margins have zero color mismatch
        global::Android.Views.View? current = bottomView.Parent as global::Android.Views.View;
        int depth = 0;
        while (current != null && depth < 3)
        {
            current.SetBackgroundColor(canvasColor);
            current = current.Parent as global::Android.Views.View;
            depth++;
        }

        var states = new int[][]
        {
            new int[] { global::Android.Resource.Attribute.StateChecked },
            new int[] { -global::Android.Resource.Attribute.StateChecked }
        };
        var colors = new int[]
        {
            global::Android.Graphics.Color.ParseColor(activeHex),
            global::Android.Graphics.Color.ParseColor(inactiveHex)
        };
        var colorStateList = new ColorStateList(states, colors);

        bottomView.ItemIconTintList = colorStateList;
        bottomView.ItemTextColor = colorStateList;
        bottomView.ItemActiveIndicatorColor = ColorStateList.ValueOf(global::Android.Graphics.Color.ParseColor(indicatorHex));

        var shape = new GradientDrawable();
        shape.SetShape(ShapeType.Rectangle);
        shape.SetCornerRadius(20 * density);
        shape.SetColor(global::Android.Graphics.Color.ParseColor(bgHex));
        shape.SetStroke((int)(1.2f * density), global::Android.Graphics.Color.ParseColor(borderHex));
        bottomView.Background = shape;

        bottomView.ItemRippleColor = ColorStateList.ValueOf(global::Android.Graphics.Color.ParseColor(rippleHex));
    }

    private static void OnBottomViewItemReselected(object? sender, Google.Android.Material.Navigation.NavigationBarView.ItemReselectedEventArgs e)
    {
        try
        {
            if (Microsoft.Maui.Controls.Shell.Current is AppShell appShell)
            {
                appShell.ResetSubpagesToRoot();
            }
        }
        catch
        {
        }
    }
}
#endif
