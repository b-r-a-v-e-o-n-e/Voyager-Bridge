# Voyager Bridge 1.2

Android barcode scanner keyboard bridge. Supports Bluetooth Classic RFCOMM/SPP and text-based BLE GATT notifications. Honeywell Voyager 1202g remains the default SPP configuration. No advertising, internet permission or barcode history.

## Build in GitHub

Copy the contents of the VoyagerBridge directory, including .github, to the repository root. Push to GitHub or choose Actions → Build Android APK → Run workflow. Download the VoyagerBridge-debug artifact and extract app-debug.apk. The known working Ubuntu 24.04 workflow uses the preinstalled Android SDK command-line tools, Android API 35, JDK 17, AGP 8.7.3 and Gradle 8.9. No wrapper is necessary. It runs the framing, UUID and legacy insertion unit tests, APK build and lint.

The package ID is unchanged (bg.voyager.bridge). A same-key installation preserves the old settings. GitHub-hosted runners may generate a different debug signing key on each build; if Android rejects the upgrade due to signing, uninstall the old APK and install the new one (local settings will be cleared). Use a persistent signing key for reliable upgrades.

## Usage (EN)

1. Select English or Čeština at the top. System language selects Czech on Czech Android, English elsewhere.
2. Pair your scanner in Android settings. For Honeywell Voyager 1202g select Non-Base BT Connection, use PIN 0000 if requested, close Serial Bluetooth Terminal and select Bluetooth Classic (SPP / RFCOMM).
3. Select your scanner and press Connect / save scanner. The last connected configuration (address, mode and UUIDs) is saved. Automatic startup on opening the app or after phone boot is enabled by default; automatic reconnect retries every 3 seconds. Stop disables startup until you press Connect again. Changing transport, UUIDs or framing options requires reconnecting to apply them.
4. Under Barcode input method select Automatic (recommended) or Keep Gboard / any keyboard (Accessibility). Tap Open Accessibility settings and enable Voyager Bridge – barcode input. Keep Gboard selected as your system keyboard. Alternatively select Voyager keyboard only and activate the Voyager IME. Focus an editable input field before scanning. Use the test field and Received / Submitted counters to verify. ENTER, TAB or no suffix is configurable.
5. For BLE, choose Bluetooth LE (GATT notifications). Use a paired device, enter its address manually, or tap Find nearby BLE scanners and select one. The app scans for 10 seconds on request only. Android 8–11 requires location permission (and possibly location services enabled) for BLE scanning; Android 12+ uses Nearby Devices. No location is stored. The app recognizes Nordic UART (6E400001 / TX 6E400003) and FFE0/FFE1 UART services. For other plain-text GATT profiles enter both service and notification characteristic UUIDs. Full 128-bit, 16-bit and 32-bit UUID forms are accepted. BLE devices using rotating addresses should be bonded first if possible. No automatic discovery after each restart is attempted.
6. For native Bluetooth HID scanners, simply pair in Android Bluetooth settings and use any regular keyboard. The operating system handles HID barcode input directly; do not connect as SPP/BLE UART. Vendor-specific binary SDK protocols, encrypted/proprietary framing and HID GATT reports are not decoded by the bridge.
7. For SPP devices with nonstandard serial service UUID, supply it in Custom RFCOMM service UUID. Keep insecure fallback disabled unless needed for trusted legacy hardware.
8. CR/LF delimiters are enabled always. Enable incoming TAB separation when required. For devices with no delimiter use the optional 250 ms quiet-time framing (may split slow scans or combine very fast scans). Text data is decoded as UTF-8/ASCII.

The app connects one saved scanner at a time; it does not aggregate multiple devices simultaneously. The last saved scanner and protocol are used on boot, after user unlock. Android may prevent auto-start if the app was force-stopped, the device has aggressive battery restrictions, or Bluetooth permissions were revoked. Open the app and press Connect if needed. No root is used. Accessibility permission is required only for the new Gboard-compatible route. Standard editable fields are supported; password fields and the lock screen are intentionally excluded. The original IME remains available with English/Czech layouts.

## Gboard-compatible input and privacy

- Android 13+ uses the official accessibility input-method API to commit the scanned text at the active cursor. This service does not request window-content retrieval, does not call surrounding-text APIs, and does not record keyboard input.
- Android 8–12 uses ACTION_SET_TEXT on the currently focused editable field. It temporarily reads that field to preserve existing text and selection; does not browse other fields, save the content, use the clipboard or request gestures. When selection is not exposed, it appends the barcode. On these versions ENTER is supported for advertised editor actions (Android 11+) or multiline fields; TAB attempts to focus the next editable field. Some apps will not support these actions.
- Automatic chooses the original IME if Voyager is the active keyboard; otherwise it uses the Accessibility path. The explicit two modes allow selecting either route. Each scan is sent through exactly one route, so the two mechanisms cannot duplicate the same scan.
- Submitted means a request was sent or accepted by the input API, not a confirmation from the target app. If no suitable field is active, the scan is dropped rather than queued for another field. Some apps reject accessibility input or restrict ENTER/TAB. Finish any manual text composition before scanning.
- On Android 13+ the separate legacy service is disabled, with the modern service enabled instead. If upgrading the OS across Android 13, enable the new service again if needed. If Android blocks Accessibility for a sideloaded APK, review the app's own source and Google's restricted-settings guidance: https://support.google.com/android/answer/12623953 . The app never changes accessibility permissions automatically.

## Použití (CZ)

- V horní části vyberte Čeština. Spárujte čtečku v nastavení Bluetooth.
- Pro Honeywell 1202g použijte režim Non-Base BT Connection a Bluetooth Classic (SPP / RFCOMM). Vyberte čtečku a stiskněte Připojit / uložit čtečku.
- Aplikace si uloží poslední čtečku a režim, automaticky se spustí po otevření aplikace nebo po zapnutí telefonu a obnoví spojení. Zastavit vypne automatické připojování až do dalšího ručního připojení.
- Pro zachování Gboard zvolte Automaticky nebo Zachovat Gboard / jinou klávesnici (Přístupnost). Otevřete nastavení přístupnosti a povolte Voyager Bridge – vstup čárových kódů. Alternativně lze používat klávesnici Voyager. Klepněte do textového pole a naskenujte kód. Po kódu lze přidat ENTER, TAB nebo nic.
- Android 13+ používá vstupní rozhraní přístupnosti bez čtení obsahu obrazovky. Android 8–12 čte pouze aktivní textové pole při skenování, aby zachoval původní text. Neukládá obsah ani nepoužívá schránku. Pole pro hesla jsou vyloučena. Některé aplikace nepodporují ENTER/TAB.
- V režimu Bluetooth LE vyhledejte zařízení, vyberte spárované zařízení nebo zadejte MAC. Podporovány jsou textové profily Nordic UART a FFE0/FFE1 nebo vlastní UUID služby a charakteristiky. Čtečky HID se připojují přímo v nastavení Androidu.
- Aplikace neukládá čárové kódy a nemá přístup k internetu. Připojuje pouze jednu uloženou čtečku současně. U zařízení s omezením běhu na pozadí může být nutné otevřít aplikaci ručně.
