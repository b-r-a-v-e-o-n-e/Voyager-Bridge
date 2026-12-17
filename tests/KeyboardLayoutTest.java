package bg.voyager.bridge;
public final class KeyboardLayoutTest {
    public static void main(String[] args) {
        String[] en=KeyboardLayout.letters(false), cs=KeyboardLayout.letters(true);
        if (!String.join("",en).equals("qwertyuiopasdfghjklzxcvbnm")) throw new AssertionError();
        if (!String.join("",cs).equals("qwertzuiopasdfghjklyxcvbnm")) throw new AssertionError();
        if (!KeyboardLayout.alternatives('e',true).contains("ě") ||
                !KeyboardLayout.alternatives('u',true).contains("ů")) throw new AssertionError();
        if (!KeyboardLayout.letter('č',1).equals("Č") ||
                !KeyboardLayout.letter('a',0).equals("a")) throw new AssertionError();
        if (KeyboardLayout.symbols(false)[0].length()!=10 ||
                KeyboardLayout.symbols(true)[0].length()!=10) throw new AssertionError();
        System.out.println("Keyboard layouts: OK");
    }
}
