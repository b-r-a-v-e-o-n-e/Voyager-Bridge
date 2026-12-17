package bg.voyager.bridge;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class BarcodeFramerTest {
    static void send(BarcodeFramer p, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        p.accept(b, b.length);
    }
    public static void main(String[] args) {
        List<String> got = new ArrayList<>();
        BarcodeFramer p = new BarcodeFramer(got::add);
        send(p, "0012"); send(p, "34\r"); send(p, "\nABC\n\rZ\r");
        send(p, "partial"); p.clear();
        send(p, "без CR"); p.finish();
        send(p, "x".repeat(8193) + "\rOK\r");
        if (!got.equals(Arrays.asList("001234","ABC","Z","без CR","OK")))
            throw new AssertionError(got);
        got.clear();
        p=new BarcodeFramer(got::add,true);
        send(p,"a\tb\r\n");
        if (!got.equals(Arrays.asList("a","b"))) throw new AssertionError(got);
        got.clear();
        p=new BarcodeFramer(got::add);
        send(p,"a\tb\r");
        if (!got.equals(Arrays.asList("a\tb"))) throw new AssertionError(got);
        System.out.println("Barcode framing: OK");
    }
}
