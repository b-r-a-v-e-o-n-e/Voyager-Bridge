package bg.voyager.bridge;

import android.inputmethodservice.InputMethodService;
import android.content.Context;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.text.InputType;
import android.graphics.Color;

public final class ScannerKeyboard extends InputMethodService {
    private static ScannerKeyboard instance;
    private boolean editing, caps;
    private LinearLayout panel;
    @Override public void onCreate() { super.onCreate(); instance = this; }
    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }
    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        editing = info != null && info.inputType != InputType.TYPE_NULL;
    }
    @Override public void onFinishInput() { editing = false; super.onFinishInput(); }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    /** Called only on the main thread. Never queue data for a later unrelated field. */
    static boolean deliver(String barcode, String suffix) {
        ScannerKeyboard k = instance;
        if (k == null || !k.editing) return false;
        InputConnection ic = k.getCurrentInputConnection();
        EditorInfo info = k.getCurrentInputEditorInfo();
        if (ic == null || info == null) return false;
        int kind = info.inputType & InputType.TYPE_MASK_CLASS;
        int variation = info.inputType & InputType.TYPE_MASK_VARIATION;
        if ((kind == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD))
            return false;
        try {
            if (!ic.commitText(barcode, 1)) return false;
            if ("ENTER".equals(suffix)) k.enter(ic);
            else if ("TAB".equals(suffix)) k.key(ic, KeyEvent.KEYCODE_TAB);
            return true;
        } catch (RuntimeException e) { return false; }
    }
    private void key(InputConnection ic, int key) {
        if (ic == null) return;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }
    private void enter(InputConnection ic) {
        if (ic == null) return;
        EditorInfo info = getCurrentInputEditorInfo();
        if (info != null) {
            int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED &&
                    (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
                    ic.performEditorAction(action)) return;
        }
        key(ic, KeyEvent.KEYCODE_ENTER);
    }
    @Override public View onCreateInputView() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(3, 5, 3, 5);
        panel.setBackgroundColor(Color.rgb(226,232,240));
        rebuild();
        return panel;
    }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (panel != null) rebuild();
    }
    private void rebuild() {
        panel.removeAllViews();
        TextView header = new TextView(this);
        header.setText(LocaleSupport.text(this,R.string.keyboard_header));
        header.setGravity(Gravity.CENTER);
        header.setTextColor(Color.rgb(30,41,59));
        panel.addView(header);
        boolean czech = "cs".equals(LocaleSupport.localized(this).getResources().getConfiguration().getLocales().get(0).getLanguage());
        String[] rows = czech ? new String[]{"1234567890","ěščřžýáíéúů","qwertzuiop","asdfghjkl","yxcvbnm"} :
                new String[]{"1234567890","qwertyuiop","asdfghjkl","zxcvbnm"};
        for (String line : rows) {
            LinearLayout row = row();
            for (char c : line.toCharArray()) {
                String value = String.valueOf(caps ? Character.toUpperCase(c) : c);
                button(row, value, 1, () -> type(value));
            }
        }
        LinearLayout row = row();
        button(row, "⇧", 1, () -> { caps = !caps; rebuild(); });
        button(row, "-", 1, () -> type("-"));
        button(row, ".", 1, () -> type("."));
        button(row, LocaleSupport.text(this,R.string.space), 3, () -> type(" "));
        button(row, "⌫", 1, () -> key(getCurrentInputConnection(),KeyEvent.KEYCODE_DEL));
        button(row, "↵", 1, () -> enter(getCurrentInputConnection()));
        LinearLayout controls = row();
        button(controls, "TAB", 1, () -> key(getCurrentInputConnection(), KeyEvent.KEYCODE_TAB));
        button(controls, LocaleSupport.text(this,R.string.keyboards), 2, () ->
                ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker());
        button(controls, LocaleSupport.text(this,R.string.hide), 1, () -> requestHideSelf(0));
    }
    private void type(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s,1);
    }
    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(row);
        return row;
    }
    private void button(LinearLayout row, String title, int weight, Runnable action) {
        Button b = new Button(this);
        b.setText(title); b.setAllCaps(false); b.setTextSize(15);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(0,0,0,0);
        int height = (int)(42 * getResources().getDisplayMetrics().density);
        row.addView(b,new LinearLayout.LayoutParams(0,height,weight));
        b.setOnClickListener(v -> action.run());
    }
}
