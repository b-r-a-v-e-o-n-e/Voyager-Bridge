package bg.voyager.bridge;

import java.util.Locale;

/** Layout data independent of Android; also used in CI tests. */
final class KeyboardLayout {
    static String[] letters(boolean czech) {
        return czech ? new String[]{"qwertzuiop","asdfghjkl","yxcvbnm"}
                : new String[]{"qwertyuiop","asdfghjkl","zxcvbnm"};
    }
    static String[] symbols(boolean second) {
        return second ? new String[]{"~`|•√π÷×¶∆","£€¥¢©®™✓°","§µ±≠≤≥{}"}
                : new String[]{"1234567890","@#$%&-+()","!\"':;/?*"};
    }
    static String alternatives(char letter,boolean czech) {
        if (!czech) {
            switch (letter) {
                case 'a': return "áàâäæ";
                case 'e': return "éèêë";
                case 'i': return "íìîï";
                case 'o': return "óòôöø";
                case 'u': return "úùûü";
                case 'n': return "ñ";
                case 'c': return "ç";
                default: return "";
            }
        }
        switch (letter) {
            case 'a': return "á";
            case 'c': return "č";
            case 'd': return "ď";
            case 'e': return "ěé";
            case 'i': return "í";
            case 'n': return "ň";
            case 'o': return "ó";
            case 'r': return "ř";
            case 's': return "š";
            case 't': return "ť";
            case 'u': return "ůú";
            case 'y': return "ý";
            case 'z': return "ž";
            default: return "";
        }
    }
    static String letter(char c,int shift) {
        String s=String.valueOf(c);
        return shift==0?s:s.toUpperCase(Locale.ROOT);
    }
}
