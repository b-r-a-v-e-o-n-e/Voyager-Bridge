package bg.voyager.bridge;

/** Pure helper for legacy accessibility insertion; no text is stored beyond the call. */
final class TextEdit {
    final String text;
    final int cursor;
    private TextEdit(String text,int cursor) { this.text=text; this.cursor=cursor; }
    static TextEdit insert(CharSequence value, boolean hint, int start, int end, String added) {
        String old = hint || value == null ? "" : value.toString();
        if (hint || start < 0 || end < 0 || start > old.length() || end > old.length())
            start=end=old.length();
        int left=Math.min(start,end), right=Math.max(start,end);
        return new TextEdit(old.substring(0,left)+added+old.substring(right),left+added.length());
    }
}
