# Voyager Bridge 1.3

Android barcode scanner keyboard bridge. Supports Bluetooth Classic RFCOMM/SPP and text-based BLE GATT notifications. Honeywell Voyager 1202g remains the default SPP configuration. No advertising, internet permission or barcode history.

## Build in GitHub

Copy the contents of the VoyagerBridge directory, including .github, to the repository root. Push to GitHub or choose Actions → Build Android APK → Run workflow. Download the VoyagerBridge-debug artifact and extract app-debug.apk. The known working Ubuntu 24.04 workflow uses the preinstalled Android SDK command-line tools, Android API 35, JDK 17, AGP 8.7.3 and Gradle 8.9. No wrapper is necessary. It runs the framing, UUID and keyboard-layout unit tests, APK build and lint.

The package ID is unchanged (bg.voyager.bridge). A same-key installation preserves the old settings. GitHub-hosted runners may generate a different debug signing key on each build; if Android rejects the upgrade due to signing, uninstall the old APK and install the new one (local settings will be cleared). Use a persistent signing key for reliable upgrades.

## Usage (EN)

1. Select English or Čeština at the top. System language selects Czech on Czech Android, English elsewhere.
2. Pair your scanner in Android settings. For Honeywell Voyager 1202g select Non-Base BT Connection, use PIN 0000 if requested, close Serial Bluetooth Terminal and select Bluetooth Classic (SPP / RFCOMM).
3. Select your scanner and press Connect / save scanner. The last connected configuration (address, mode and UUIDs) is saved. Automatic startup on opening the app or after phone boot is enabled by default; automatic reconnect retries every 3 seconds. Stop disables startup until you press Connect again. Changing transport, UUIDs or framing options requires reconnecting to apply them.
4. Enable and select Voyager keyboard; focus an editable input field before scanning. Use the test field and Received / Inserted counters to verify. ENTER, TAB or no suffix is configurable.
5. For BLE, choose Bluetooth LE (GATT notifications). Use a paired device, enter its address manually, or tap Find nearby BLE scanners and select one. The app scans for 10 seconds on request only. Android 8–11 requires location permission (and possibly location services enabled) for BLE scanning; Android 12+ uses Nearby Devices. No location is stored. The app recognizes Nordic UART (6E400001 / TX 6E400003) and FFE0/FFE1 UART services. For other plain-text GATT profiles enter both service and notification characteristic UUIDs. Full 128-bit, 16-bit and 32-bit UUID forms are accepted. BLE devices using rotating addresses should be bonded first if possible. No automatic discovery after each restart is attempted.
6. For native Bluetooth HID scanners, simply pair in Android Bluetooth settings and use any regular keyboard. The operating system handles HID barcode input directly; do not connect as SPP/BLE UART. Vendor-specific binary SDK protocols, encrypted/proprietary framing and HID GATT reports are not decoded by the bridge.
7. For SPP devices with nonstandard serial service UUID, supply it in Custom RFCOMM service UUID. Keep insecure fallback disabled unless needed for trusted legacy hardware.
8. CR/LF delimiters are enabled always. Enable incoming TAB separation when required. For devices with no delimiter use the optional 250 ms quiet-time framing (may split slow scans or combine very fast scans). Text data is decoded as UTF-8/ASCII.

The app connects one saved scanner at a time; it does not aggregate multiple devices simultaneously. The last saved scanner and protocol are used on boot, after user unlock. Android may prevent auto-start if the app was force-stopped, the device has aggressive battery restrictions, or Bluetooth permissions were revoked. Open the app and press Connect if needed. No root or Accessibility service is used. Version 1.3 is based on the working 1.1 Bluetooth bridge, with a redesigned native keyboard. The keyboard must remain selected for direct SPP/BLE insertion; native HID scanners work independently. Barcode insertion into password fields and the lock screen is intentionally blocked. Manual typing still works normally.

## Voyager keyboard

- Original modern Android-style keyboard design with rounded keys, teal action buttons, subtle press feedback and a scanner connection indicator.
- English QWERTY and Czech QWERTZ. Tap EN/CZ in the toolbar to switch independently of the app language.
- Long-press letters to choose accents. If several alternatives exist, select in the toolbar. Long-press the top row for digits when the optional number row is hidden. Long-press the space bar or EN/CZ to open Android's keyboard picker.
- Shift is one-shot; double-tap quickly for caps lock. Hold backspace to repeat. Access symbols using ?123 and #+=, and return using ABC. Numeric editors get a numeric keypad automatically.
- Keyboard appearance: system, light or dark theme; toggle number row and key haptics. These options are local and work offline.
- There is no dictionary, prediction, swipe typing, voice typing or clipboard manager. The design is visually distinct from Gboard and the keyboard is intended for fast barcode-assisted work.
- The APK contains no Accessibility service, accessibility permission, or Internet permission. Removing Accessibility removes the particular permission that triggered the earlier installation block, but does not guarantee Play Protect approval. For any further warning, review the exact message and use the official appeal process.

## Použití (CZ)

- V horní části vyberte Čeština. Spárujte čtečku v nastavení Bluetooth.
- Pro Honeywell 1202g použijte režim Non-Base BT Connection a Bluetooth Classic (SPP / RFCOMM). Vyberte čtečku a stiskněte Připojit / uložit čtečku.
- Aplikace si uloží poslední čtečku a režim, automaticky se spustí po otevření aplikace nebo po zapnutí telefonu a obnoví spojení. Zastavit vypne automatické připojování až do dalšího ručního připojení.
- Povolte klávesnici Voyager a vyberte ji jako aktivní. Klepněte do textového pole a naskenujte kód. Po kódu lze přidat ENTER, TAB nebo nic.
- Klávesnice má nový vzhled, světlý a tmavý motiv, anglické QWERTY a české QWERTZ. Podržením písmena vyberete diakritiku, delším podržením mezerníku přepnete systémovou klávesnici. Nastavit lze také řadu číslic a vibrace. Aplikace nepoužívá službu přístupnosti.
- V režimu Bluetooth LE vyhledejte zařízení, vyberte spárované zařízení nebo zadejte MAC. Podporovány jsou textové profily Nordic UART a FFE0/FFE1 nebo vlastní UUID služby a charakteristiky. Čtečky HID se připojují přímo v nastavení Androidu.
- Aplikace neukládá čárové kódy a nemá přístup k internetu. Připojuje pouze jednu uloženou čtečku současně. U zařízení s omezením běhu na pozadí může být nutné otevřít aplikaci ručně.
