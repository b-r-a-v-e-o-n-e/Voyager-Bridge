package bg.voyager.bridge;
import java.util.UUID;
import java.util.Locale;
final class ProfileUuid {
    static UUID parse(String raw) {
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.matches("[0-9a-f]{4}")) value = "0000" + value;
        if (value.matches("[0-9a-f]{8}")) value += "-0000-1000-8000-00805f9b34fb";
        if (!value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
            throw new IllegalArgumentException("Invalid UUID");
        return UUID.fromString(value);
    }
}
