package bg.voyager.bridge;

import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;

/** Android 8–12: edit only the focused, visible, non-password text node when a scan arrives. */
@SuppressWarnings("deprecation")
public final class LegacyScannerAccessibility extends ScannerAccessibility {
    private static final int MAX_FIELD_LENGTH = 100000;
    private static boolean eligible(AccessibilityNodeInfo n) {
        return n != null && n.isEditable() && n.isEnabled() && n.isVisibleToUser()
                && !n.isPassword() && !ScannerInput.password(n.getInputType());
    }
    @Override boolean insert(String barcode,String suffix) {
        if (Build.VERSION.SDK_INT >= 33) return false;
        AccessibilityNodeInfo root=getRootInActiveWindow(), node=null;
        if (root == null) return false;
        try {
            node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (!eligible(node) || !node.isFocused() ||
                    !node.getActionList().contains(AccessibilityAction.ACTION_SET_TEXT)) return false;
            boolean enter = "ENTER".equals(suffix);
            boolean imeEnter = enter && Build.VERSION.SDK_INT >= 30 && supportsImeEnter(node);
            boolean multiline=(node.getInputType() & InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT &&
                    (node.getInputType() & InputType.TYPE_TEXT_FLAG_MULTI_LINE)!=0;
            CharSequence old=node.getText();
            if (old!=null && old.length()>MAX_FIELD_LENGTH) return false;
            TextEdit edited=TextEdit.insert(old,node.isShowingHintText(),
                    node.getTextSelectionStart(),node.getTextSelectionEnd(),
                    enter && !imeEnter && multiline ? barcode+"\n" : barcode);
            if (edited.text.length()>MAX_FIELD_LENGTH) return false;
            Bundle text=new Bundle();
            text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,edited.text);
            if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text)) return false;
            try {
                Bundle selection=new Bundle();
                selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,edited.cursor);
                selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,edited.cursor);
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,selection);
                if (imeEnter && Build.VERSION.SDK_INT>=30) performImeEnter(node);
                else if ("TAB".equals(suffix)) focusNext(node);
            } catch (RuntimeException ignored) {}
            return true;
        } finally {
            if (node!=null && node!=root) node.recycle();
            root.recycle();
        }
    }
    private static void focusNext(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo next=node.focusSearch(View.FOCUS_FORWARD);
        if (next==null) return;
        try {
            if (eligible(next) && next.getWindowId()==node.getWindowId())
                next.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        } finally { if(next!=node) next.recycle(); }
    }
    @android.annotation.TargetApi(30)
    private static boolean supportsImeEnter(AccessibilityNodeInfo node) {
        return node.getActionList().contains(AccessibilityAction.ACTION_IME_ENTER);
    }
    @android.annotation.TargetApi(30)
    private static void performImeEnter(AccessibilityNodeInfo node) {
        node.performAction(AccessibilityAction.ACTION_IME_ENTER.getId());
    }
}
