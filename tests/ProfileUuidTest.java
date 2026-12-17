package bg.voyager.bridge;
public final class ProfileUuidTest {
    public static void main(String[] args) {
        String expected="0000ffe1-0000-1000-8000-00805f9b34fb";
        if (!expected.equals(ProfileUuid.parse("FFE1").toString())) throw new AssertionError();
        if (!expected.equals(ProfileUuid.parse("0000ffe1").toString())) throw new AssertionError();
        if (!expected.equals(ProfileUuid.parse(expected).toString())) throw new AssertionError();
        try { ProfileUuid.parse("invalid"); throw new AssertionError(); }
        catch (IllegalArgumentException expectedError) {}
        System.out.println("UUID profiles: OK");
    }
}
