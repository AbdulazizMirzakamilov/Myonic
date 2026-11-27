using Android.App;
using Android.Content;
using Microsoft.Extensions.DependencyInjection;
using Myonic.Core.Services;

namespace Myonic.Platforms.Android;

[BroadcastReceiver(Enabled = true, Exported = true)]
[IntentFilter([Intent.ActionBootCompleted, "android.intent.action.QUICKBOOT_POWERON"])]
public class BootCompletedReceiver : BroadcastReceiver
{
    public override void OnReceive(Context? context, Intent? intent)
    {
        if (context == null || intent == null) return;

        var action = intent.Action;
        if (action != Intent.ActionBootCompleted && action != "android.intent.action.QUICKBOOT_POWERON")
            return;

        var pendingResult = GoAsync();
        _ = Task.Run(async () =>
        {
            try
            {
                var notificationService = IPlatformApplication.Current?.Services.GetService<INotificationService>();
                if (notificationService != null)
                {
                    await notificationService.SyncScheduledRemindersAsync();
                }
            }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[BootCompletedReceiver] Resync failed: {ex.Message}");
            }
            finally
            {
                pendingResult?.Finish();
            }
        });
    }
}
