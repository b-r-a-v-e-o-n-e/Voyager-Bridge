package bg.voyager.bridge;

import android.accessibilityservice.InputMethod;
import android.annotation.TargetApi;
import android.os.Build;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.KeyCharacterMap;
import android.os.SystemClock;
import android.view.inputmethod.EditorInfo;

/** Android 13+: uses the accessible input connection, without retrieving window content. */
@TargetApi(33)
public final class ModernScannerAccessibility extends ScannerAccessibility {
    @Override public InputMethod onCreateInputMethod() {
        return new InputMethod(this) {
            // Do not finish composition on behalf of the user's normal keyboard.
            @Override public void onFinishInput() {}
        };
    }

    @Override boolean insert(String barcode,String suffix) {
        if (Build.VERSION.SDK_INT < 33) return false;
        InputMethod method = getInputMethod();
        if (method == null || !method.getCurrentInputStarted()) return false;
        EditorInfo info = method.getCurrentInputEditorInfo();
        InputMethod.AccessibilityInputConnection connection = method.getCurrentInputConnection();
        if (connection == null || info == null || info.inputType == InputType.TYPE_NULL ||
                ScannerInput.password(info.inputType)) return false;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        boolean enter = "ENTER".equals(suffix);
        boolean multiLine = (info.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
                (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        boolean editorEnter = enter && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
                (info.actionLabel != null || (action != EditorInfo.IME_ACTION_NONE &&
                        action != EditorInfo.IME_ACTION_UNSPECIFIED));
        boolean lineBreak = enter && !editorEnter && multiLine;
        connection.commitText(lineBreak ? barcode+"\n" : barcode,1,null);
        // API is void/asynchronous. Count this as submitted; do not make a second attempt.
        try {
            if (editorEnter) connection.performEditorAction(info.actionLabel != null ? info.actionId : action);
            else if (enter && !lineBreak) key(connection,KeyEvent.KEYCODE_ENTER);
            else if ("TAB".equals(suffix)) {
                if (action == EditorInfo.IME_ACTION_NEXT ||
                        (info.imeOptions & EditorInfo.IME_FLAG_NAVIGATE_NEXT) != 0)
                    connection.performEditorAction(EditorInfo.IME_ACTION_NEXT);
                else key(connection,KeyEvent.KEYCODE_TAB);
            }
        } catch (RuntimeException ignored) {
            // Text submission succeeded; never duplicate it because a suffix failed.
        }
        return true;
    }
    private static void key(InputMethod.AccessibilityInputConnection c, int code) {
        long time = SystemClock.uptimeMillis();
        int flags = KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE;
        c.sendKeyEvent(new KeyEvent(time,time,KeyEvent.ACTION_DOWN,code,0,0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,0,flags));
        c.sendKeyEvent(new KeyEvent(time,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,code,0,0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,0,flags));
    }
}
