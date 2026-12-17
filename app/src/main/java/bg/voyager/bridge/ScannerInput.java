package bg.voyager.bridge;

import android.app.KeyguardManager;
import android.content.Context;
import android.provider.Settings;
import android.text.InputType;

final class ScannerInput {
    static boolean voyagerSelected(Context context) {
        String current = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        return current != null && current.startsWith(context.getPackageName()+"/");
    }
    static boolean password(int type) {
        int kind = type & InputType.TYPE_MASK_CLASS;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        return (kind == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }
    static boolean locked(Context context) {
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        return keyguard != null && (keyguard.isKeyguardLocked() || keyguard.isDeviceLocked());
    }
    static boolean deliver(Context context, String mode, String barcode, String suffix) {
        if (locked(context)) return false;
        // Exactly one route per scan. Never retry through a second route after a submission.
        boolean keyboard = "IME".equals(mode) ||
                (!"ACCESSIBILITY".equals(mode) && voyagerSelected(context));
        if (keyboard) return voyagerSelected(context) && ScannerKeyboard.deliver(barcode,suffix);
        return ScannerAccessibility.deliver(barcode,suffix);
    }
}
