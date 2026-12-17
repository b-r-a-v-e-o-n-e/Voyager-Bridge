package bg.voyager.bridge;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** CR/LF framing. A CRLF pair is one separator; empty records are ignored. */
final class BarcodeFramer {
    private final ByteArrayOutputStream pending = new ByteArrayOutputStream();
    private final Consumer<String> output;
    private boolean overflow;
    private final boolean tabSeparator;
    BarcodeFramer(Consumer<String> output) { this(output,false); }
    BarcodeFramer(Consumer<String> output, boolean tabSeparator) { this.output=output; this.tabSeparator=tabSeparator; }

    synchronized void accept(byte[] bytes, int count) {
        for (int i = 0; i < count; i++) {
            int b = bytes[i] & 255;
            if (b == 13 || b == 10 || (tabSeparator && b == 9)) finish();
            else if (!overflow) {
                if (pending.size() >= 8192) {
                    pending.reset();
                    overflow = true;
                } else pending.write(b);
            }
        }
    }

    synchronized void finish() {
        if (!overflow && pending.size() > 0) {
            String result = new String(pending.toByteArray(), StandardCharsets.UTF_8);
            pending.reset();
            output.accept(result);
        } else pending.reset();
        overflow = false;
    }

    synchronized void clear() { pending.reset(); overflow = false; }
}
