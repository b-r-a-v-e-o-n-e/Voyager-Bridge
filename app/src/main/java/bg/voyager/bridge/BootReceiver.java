package bg.voyager.bridge;

import android.content.*;
import android.os.Build;
import android.content.pm.PackageManager;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SharedPreferences p = context.getSharedPreferences(ScannerService.PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("autostart", true) || !p.getBoolean("enabled", true) ||
                p.getString("address", "").isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            context.startForegroundService(new Intent(context, ScannerService.class).setAction(ScannerService.START));
        } catch (RuntimeException ignored) {
            // OEM background-start restrictions may require opening the app.
        }
    }
}
