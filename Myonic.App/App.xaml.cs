using Myonic.Core.Services;
using Myonic.Services;

namespace Myonic
{
    public partial class App : Application
    {
        private readonly IThemeService _themeService;
        private readonly INotificationService _notificationService;

        public App(IThemeService themeService, INotificationService notificationService)
        {
            InitializeComponent();
            _themeService = themeService;
            _themeService.Initialize();
            _notificationService = notificationService;

            // Background initial sync of scheduled notifications
            Task.Run(async () =>
            {
                try
                {
                    await _notificationService.SyncScheduledRemindersAsync();
                }
                catch
                {
                    // Ignore startup sync errors
                }
            });
        }

        protected override Window CreateWindow(IActivationState? activationState)
        {
            var window = new Window(new AppShell());

            window.Resumed += (s, e) =>
            {
                _ = _notificationService.SyncScheduledRemindersAsync();
            };

#if WINDOWS
            window.MinimumWidth = 980;
            window.MinimumHeight = 640;
            window.Width = 1200;
            window.Height = 800;
            window.Title = "Myonic";

            window.HandlerChanged += (s, e) =>
            {
                ApplyWindowsTitleBar(window, _themeService.IsDark);
            };

            window.Created += (s, e) =>
            {
                ApplyWindowsTitleBar(window, _themeService.IsDark);
            };

            _themeService.ThemeChanged += isDark =>
            {
                MainThread.BeginInvokeOnMainThread(() =>
                {
                    ApplyWindowsTitleBar(window, isDark);
                });
            };
#endif

            return window;
        }

#if WINDOWS
        public static void ApplyWindowsTitleBar(Window window, bool isDark)
        {
            try
            {
                if (window.Handler?.PlatformView is Microsoft.UI.Xaml.Window nativeWindow)
                {
                    if (nativeWindow.Content is Microsoft.UI.Xaml.FrameworkElement rootElement)
                    {
                        rootElement.RequestedTheme = isDark
                            ? Microsoft.UI.Xaml.ElementTheme.Dark
                            : Microsoft.UI.Xaml.ElementTheme.Light;
                    }

                    var handle = WinRT.Interop.WindowNative.GetWindowHandle(nativeWindow);
                    var windowId = Microsoft.UI.Win32Interop.GetWindowIdFromWindow(handle);
                    var appWindow = Microsoft.UI.Windowing.AppWindow.GetFromWindowId(windowId);

                    if (appWindow != null)
                    {
                        var iconPath = Path.Combine(AppContext.BaseDirectory, "appicon.ico");
                        if (File.Exists(iconPath))
                        {
                            appWindow.SetIcon(iconPath);
                        }
                    }

                    if (appWindow?.TitleBar != null && Microsoft.UI.Windowing.AppWindowTitleBar.IsCustomizationSupported())
                    {
                        var titleBar = appWindow.TitleBar;
                        // Light: #F6F7F6 canvas; Dark: #042325 canvas
                        var bg = isDark
                            ? global::Windows.UI.Color.FromArgb(255, 4, 35, 37)
                            : global::Windows.UI.Color.FromArgb(255, 246, 247, 246);
                        var fg = isDark
                            ? global::Windows.UI.Color.FromArgb(255, 242, 247, 246)
                            : global::Windows.UI.Color.FromArgb(255, 16, 46, 45);
                        var hoverBg = isDark
                            ? global::Windows.UI.Color.FromArgb(255, 11, 74, 77)
                            : global::Windows.UI.Color.FromArgb(255, 221, 245, 242);
                        var inactiveBg = bg;
                        var inactiveFg = global::Windows.UI.Color.FromArgb(255, 132, 147, 145);

                        titleBar.BackgroundColor = bg;
                        titleBar.ForegroundColor = fg;
                        titleBar.ButtonBackgroundColor = bg;
                        titleBar.ButtonForegroundColor = fg;
                        titleBar.ButtonHoverBackgroundColor = hoverBg;
                        titleBar.ButtonHoverForegroundColor = fg;
                        titleBar.ButtonPressedBackgroundColor = hoverBg;
                        titleBar.ButtonPressedForegroundColor = fg;
                        titleBar.ButtonInactiveBackgroundColor = inactiveBg;
                        titleBar.ButtonInactiveForegroundColor = inactiveFg;
                        titleBar.InactiveBackgroundColor = inactiveBg;
                        titleBar.InactiveForegroundColor = inactiveFg;
                    }
                }
            }
            catch
            {
                // Fallback for safety
            }
        }
#endif
    }
}
