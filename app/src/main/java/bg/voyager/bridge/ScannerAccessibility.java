package bg.voyager.bridge;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

/** Only invoked for real barcode scans; no event logging, polling or storage. */
public abstract class ScannerAccessibility extends AccessibilityService {
    private static volatile ScannerAccessibility active;
    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        active = this;
    }
    @Override public boolean onUnbind(Intent intent) {
        if (active == this) active = null;
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() {
        if (active == this) active = null;
        super.onDestroy();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // Deliberately ignore all UI events. The barcode transport triggers insertion.
    }
    @Override public void onInterrupt() {}
    static boolean connected() { return active != null; }
    static boolean deliver(String barcode,String suffix) {
        ScannerAccessibility service = active;
        if (service == null || ScannerInput.locked(service)) return false;
        try { return service.insert(barcode,suffix); }
        catch (RuntimeException e) { return false; }
    }
    abstract boolean insert(String barcode,String suffix);
}
