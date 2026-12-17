package bg.voyager.bridge;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

@SuppressLint("MissingPermission")
public final class MainActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout layout;
    private Spinner devices, modes;
    private EditText manual, sppUuid, bleService, bleChar;
    private LinearLayout sppOptions, bleOptions;
    private TextView status, keyboardStatus, accessibilityStatus, routeStatus;
    private final ArrayList<BluetoothDevice> paired = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int REQUEST_PERMISSIONS = 42, REQUEST_SCAN = 43;
    private BluetoothLeScanner bleScanner;
    private ScanCallback scanCallback;
    private final Map<String,String> found = new LinkedHashMap<>();
    private final Runnable scanTimeout = () -> finishBleScan(true);
    private final Runnable ticker = new Runnable() {
        @Override public void run() { refreshStatus(); handler.postDelayed(this, 750); }
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleSupport.localized(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(ScannerService.PREFS, MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(248,250,252));
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return insets;
            });
        }
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20),dp(20),dp(20),dp(24));
        scroll.addView(layout);
        setContentView(scroll);

        TextView title = label("Voyager Bridge", 28, true);
        title.setTextColor(Color.rgb(15,23,42));
        label(getString(R.string.subtitle), 14, false);
        button("English / Čeština", this::chooseLanguage);
        section(getString(R.string.scanner_section));
        status = label(getString(R.string.stopped), 16, true);
        devices = new Spinner(this);
        layout.addView(devices, new LinearLayout.LayoutParams(-1, dp(52)));
        button(getString(R.string.refresh), this::requestAndLoad);
        button(getString(R.string.bt_settings), () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        label(getString(R.string.transport), 14, true);
        modes = new Spinner(this);
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
                new String[]{getString(R.string.spp),getString(R.string.ble)});
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modes.setAdapter(modeAdapter);
        layout.addView(modes,new LinearLayout.LayoutParams(-1, dp(52)));
        sppOptions = new LinearLayout(this);
        sppOptions.setOrientation(LinearLayout.VERTICAL);
        layout.addView(sppOptions);
        sppUuid = option(sppOptions,R.string.uuid_spp,"spp_uuid");
        bleOptions = new LinearLayout(this);
        bleOptions.setOrientation(LinearLayout.VERTICAL);
        layout.addView(bleOptions);
        manual = option(bleOptions,R.string.manual_address,"manual_address");
        bleOptions.addView(makeButton(getString(R.string.ble_scan),this::scanBle));
        TextView addressHint = new TextView(this);
        addressHint.setText(R.string.ble_scan_help);
        bleOptions.addView(addressHint);
        bleService = option(bleOptions,R.string.uuid_ble_service,"ble_service");
        bleChar = option(bleOptions,R.string.uuid_ble_char,"ble_char");
        TextView hint = new TextView(this);
        hint.setText(R.string.ble_help);
        bleOptions.addView(hint);
        boolean savedBle = "BLE".equals(prefs.getString("mode","SPP"));
        modes.setSelection(savedBle ? 1:0);
        sppOptions.setVisibility(savedBle?View.GONE:View.VISIBLE);
        bleOptions.setVisibility(savedBle?View.VISIBLE:View.GONE);
        modes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id) {
                sppOptions.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
                bleOptions.setVisibility(pos == 1 ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        label(getString(R.string.hid_help), 13, false);
        LinearLayout connectionRow = new LinearLayout(this);
        layout.addView(connectionRow);
        Button connect = makeButton(getString(R.string.connect), this::connect);
        Button disconnect = makeButton(getString(R.string.stop), () -> {
            prefs.edit().putBoolean("enabled",false).apply();
            stopService(new Intent(this, ScannerService.class));
            refreshStatus();
        });
        connectionRow.addView(connect,new LinearLayout.LayoutParams(0,dp(52),1));
        connectionRow.addView(disconnect,new LinearLayout.LayoutParams(0,dp(52),1));
        toggle(getString(R.string.autostart), "autostart", true);
        toggle(getString(R.string.reconnect), "reconnect", true);
        toggle(getString(R.string.tab_separator), "tab_separator", false);
        toggle(getString(R.string.idle), "idle", false);
        toggle(getString(R.string.insecure), "insecure", false);

        section(getString(R.string.input_section));
        label(getString(R.string.input_method),14,true);
        Spinner inputModes = new Spinner(this);
        String[] inputModeKeys={"AUTO","ACCESSIBILITY","IME"};
        ArrayAdapter<String> inputModeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,new String[]{getString(R.string.mode_auto),
                getString(R.string.mode_accessibility),getString(R.string.mode_ime)});
        inputModeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        inputModes.setAdapter(inputModeAdapter);
        layout.addView(inputModes,new LinearLayout.LayoutParams(-1,dp(52)));
        inputModes.setSelection(Math.max(0,Arrays.asList(inputModeKeys).indexOf(prefs.getString("input_mode","AUTO"))));
        routeStatus=label("",15,true);
        accessibilityStatus=label("",14,false);
        inputModes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id) {
                prefs.edit().putString("input_mode",inputModeKeys[pos]).apply();
                if (keyboardStatus != null) refreshStatus();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        label(getString(R.string.accessibility_help),13,false);
        button(getString(R.string.accessibility_enable),this::openAccessibilitySettings);
        RadioGroup suffix = new RadioGroup(this);
        suffix.setOrientation(RadioGroup.HORIZONTAL);
        String[] suffixes = {"NONE","ENTER","TAB"};
        String[] labels = {getString(R.string.none), "ENTER", "TAB"};
        for (int i=0;i<3;i++) {
            RadioButton radio = new RadioButton(this);
            radio.setText(labels[i]); radio.setId(100+i); suffix.addView(radio);
            if (suffixes[i].equals(prefs.getString("suffix","ENTER"))) suffix.check(100+i);
        }
        label(getString(R.string.suffix), 14, false);
        layout.addView(suffix);
        suffix.setOnCheckedChangeListener((group,id) -> {
            if (id >= 100 && id <= 102) prefs.edit().putString("suffix",suffixes[id-100]).apply();
        });
        keyboardStatus = label("", 14, false);
        button(getString(R.string.keyboard_enable), () ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button(getString(R.string.keyboard_select), () ->
                getSystemService(InputMethodManager.class).showInputMethodPicker());

        section(getString(R.string.test_section));
        label(getString(R.string.test_help),14,false);
        EditText test = new EditText(this);
        test.setHint(getString(R.string.test_hint));
        test.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        test.setMinLines(3);
        test.setGravity(Gravity.TOP | Gravity.START);
        layout.addView(test,new LinearLayout.LayoutParams(-1,dp(112)));
        button(getString(R.string.clear), () -> test.setText(""));
        label(getString(R.string.input_limitations),13,false);
        label(getString(R.string.privacy),13,false);
        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
        requestAndLoad();
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(sp);
        v.setTextColor(Color.rgb(51,65,85));
        if (bold) v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setPadding(0,dp(4),0,dp(4)); layout.addView(v);
        return v;
    }
    private void section(String text) {
        TextView v = label(text,20,true);
        v.setPadding(0,dp(20),0,dp(8));
    }
    private Button makeButton(String text, Runnable click) {
        Button b = new Button(this); b.setText(text); b.setAllCaps(false);
        b.setOnClickListener(v -> click.run()); return b;
    }
    private void button(String text, Runnable click) {
        layout.addView(makeButton(text,click),new LinearLayout.LayoutParams(-1,-2));
    }
    private void toggle(String title, String key, boolean def) {
        CheckBox b = new CheckBox(this); b.setText(title); b.setChecked(prefs.getBoolean(key,def));
        layout.addView(b);
        b.setOnCheckedChangeListener((v,on) -> prefs.edit().putBoolean(key,on).apply());
    }
    private boolean canConnect() {
        return Build.VERSION.SDK_INT < 31 ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }
    private void requestAndLoad() {
        ArrayList<String> permissions = new ArrayList<>();
        if (!canConnect()) permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED && !prefs.getBoolean("asked_notification",false)) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
            prefs.edit().putBoolean("asked_notification",true).apply();
        }
        if (!permissions.isEmpty()) requestPermissions(permissions.toArray(new String[0]),REQUEST_PERMISSIONS);
        else loadDevices();
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results) {
        super.onRequestPermissionsResult(code,perms,results);
        if (code == REQUEST_PERMISSIONS) { loadDevices(); maybeAutoConnect(); }
        if (code == REQUEST_SCAN) {
            if (canScan()) scanBle(); else toast(R.string.ble_scan_permission);
        }
    }
    private void loadDevices() {
        paired.clear();
        ArrayList<String> names = new ArrayList<>();
        BluetoothManager m = getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = m == null ? null : m.getAdapter();
        if (canConnect() && adapter != null) {
            try {
                if (adapter.isEnabled()) {
                    paired.addAll(adapter.getBondedDevices());
                    paired.sort(Comparator.comparing(BluetoothDevice::getAddress));
                    for (BluetoothDevice d : paired) {
                        String name = d.getName();
                        names.add((name == null ? "Bluetooth" : name)+"  ("+d.getAddress()+")");
                    }
                }
            } catch (SecurityException ignored) {}
        }
        if (names.isEmpty()) names.add(getString(R.string.no_paired));
        ArrayAdapter<String> rows = new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        rows.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        devices.setAdapter(rows);
        String previous = prefs.getString("address","");
        int chosen = -1;
        for (int i=0;i<paired.size();i++) {
            if (previous.equals(paired.get(i).getAddress())) { chosen=i; break; }
            if (chosen==-1 && names.get(i).toLowerCase(Locale.ROOT).contains("voyager")) chosen=i;
        }
        if(chosen>=0) devices.setSelection(chosen);
    }
    private boolean canScan() {
        String permission = Build.VERSION.SDK_INT >= 31 ?
                Manifest.permission.BLUETOOTH_SCAN : Manifest.permission.ACCESS_FINE_LOCATION;
        return canConnect() && checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;
    }
    private void scanBle() {
        if (!canScan()) {
            ArrayList<String> permissions=new ArrayList<>();
            if (!canConnect()) permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
            if (Build.VERSION.SDK_INT >= 31) permissions.add(Manifest.permission.BLUETOOTH_SCAN);
            else { permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
                permissions.add(Manifest.permission.ACCESS_FINE_LOCATION); }
            requestPermissions(permissions.toArray(new String[0]),REQUEST_SCAN);
            return;
        }
        finishBleScan(false);
        BluetoothManager manager=getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        if (adapter==null || !adapter.isEnabled()) { toast(R.string.bt_off); return; }
        bleScanner=adapter.getBluetoothLeScanner();
        if (bleScanner==null) { toast(R.string.ble_empty); return; }
        found.clear();
        scanCallback=new ScanCallback() {
            @Override public void onScanResult(int type,ScanResult result) {
                runOnUiThread(() -> {
                    if (scanCallback!=this) return;
                    BluetoothDevice d=result.getDevice();
                    String name=result.getScanRecord()==null?null:result.getScanRecord().getDeviceName();
                    if (name==null) name=d.getName();
                    String address=d.getAddress();
                    found.put(address,(name==null?"Bluetooth LE":name)+" ("+address+")");
                });
            }
            @Override public void onScanFailed(int code) {
                runOnUiThread(() -> {
                    if(scanCallback!=this) return;
                    finishBleScan(false);
                    Toast.makeText(MainActivity.this,getString(R.string.ble_scan_error,code),Toast.LENGTH_LONG).show();
                });
            }
        };
        try {
            bleScanner.startScan(scanCallback);
            toast(R.string.ble_scanning);
            handler.postDelayed(scanTimeout,10000);
        } catch (RuntimeException e) {
            finishBleScan(false);
            toast(R.string.ble_empty);
        }
    }
    private void finishBleScan(boolean show) {
        handler.removeCallbacks(scanTimeout);
        ScanCallback callback=scanCallback;
        scanCallback=null;
        if (bleScanner!=null && callback!=null) {
            try { bleScanner.stopScan(callback); } catch (RuntimeException ignored) {}
        }
        bleScanner=null;
        if (!show || isFinishing() || isDestroyed()) return;
        if (found.isEmpty()) { toast(R.string.ble_empty); return; }
        String[] addresses=found.keySet().toArray(new String[0]);
        String[] names=found.values().toArray(new String[0]);
        new android.app.AlertDialog.Builder(this).setTitle(R.string.ble_results)
            .setItems(names,(dialog,pos)->manual.setText(addresses[pos]))
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void chooseLanguage() {
        String[] keys = {"system","en","cs"};
        String[] names = {getString(R.string.language_system),"English","Čeština"};
        String value = prefs.getString("language","system");
        int selected = Arrays.asList(keys).indexOf(value);
        new android.app.AlertDialog.Builder(this).setTitle(R.string.language)
                .setSingleChoiceItems(names,selected,(dialog,i) -> {
                    prefs.edit().putString("language",keys[i]).apply();
                    dialog.dismiss();
                    recreate();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private EditText option(LinearLayout parent, int label, String key) {
        TextView caption = new TextView(this);
        caption.setText(label);
        parent.addView(caption);
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setText(prefs.getString(key,""));
        edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        return edit;
    }
    private void toast(int id) { Toast.makeText(this,id,Toast.LENGTH_LONG).show(); }
    private void connect() {
        if (!canConnect()) { requestAndLoad(); return; }
        boolean ble = modes.getSelectedItemPosition() == 1;
        String manualMac = manual.getText().toString().trim().toUpperCase(Locale.ROOT);
        int pos = devices.getSelectedItemPosition();
        String address;
        if (ble && !manualMac.isEmpty()) {
            if (!BluetoothAdapter.checkBluetoothAddress(manualMac)) { toast(R.string.invalid_mac); return; }
            address = manualMac;
        } else if (pos >= 0 && pos < paired.size()) address = paired.get(pos).getAddress();
        else { toast(R.string.pair_first); return; }
        String spp = sppUuid.getText().toString().trim();
        String service = bleService.getText().toString().trim();
        String characteristic = bleChar.getText().toString().trim();
        try {
            if (!ble && !spp.isEmpty()) ProfileUuid.parse(spp);
            if (ble) {
                if (service.isEmpty() != characteristic.isEmpty()) throw new IllegalArgumentException();
                if (!service.isEmpty()) { ProfileUuid.parse(service); ProfileUuid.parse(characteristic); }
            }
        } catch (IllegalArgumentException ex) { toast(R.string.invalid_uuid); return; }
        prefs.edit().putString("address",address).putBoolean("enabled",true)
                .putString("mode",ble?"BLE":"SPP").putString("manual_address",manualMac)
                .putString("spp_uuid",spp).putString("ble_service",service).putString("ble_char",characteristic)
                .apply();
        startScanner();
    }
    private void maybeAutoConnect() {
        if (canConnect() && prefs.getBoolean("autostart",true) && prefs.getBoolean("enabled",true)
                && !prefs.getString("address","").isEmpty() && !ScannerService.running) startScanner();
    }
    private void startScanner() {
        try {
            startForegroundService(new Intent(this,ScannerService.class).setAction(ScannerService.START));
        } catch (RuntimeException e) {
            Toast.makeText(this,getString(R.string.service_error,e.getClass().getSimpleName()),Toast.LENGTH_LONG).show();
        }
    }
    private void openAccessibilitySettings() {
        int description=Build.VERSION.SDK_INT>=33 ? R.string.accessibility_description_modern :
                R.string.accessibility_description_legacy;
        new android.app.AlertDialog.Builder(this).setTitle(R.string.accessibility_title)
                .setMessage(description).setPositiveButton(R.string.accessibility_continue,
                        (dialog,which)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void refreshStatus() {
        status.setText(ScannerService.statusText(this)+"\n"+getString(R.string.stats,
                ScannerService.received.get(),ScannerService.inserted.get()));
        boolean voyager=ScannerInput.voyagerSelected(this);
        boolean accessibility=ScannerAccessibility.connected();
        keyboardStatus.setText(voyager?R.string.ime_active:R.string.ime_inactive);
        accessibilityStatus.setText(accessibility?R.string.accessibility_active:R.string.accessibility_inactive);
        String mode=prefs.getString("input_mode","AUTO");
        boolean useIme="IME".equals(mode) || (!"ACCESSIBILITY".equals(mode) && voyager);
        routeStatus.setText(useIme ? (voyager?R.string.route_ime:R.string.route_unavailable)
                : (accessibility?R.string.route_accessibility:R.string.route_unavailable));
    }
    @Override protected void onResume() {
        super.onResume(); loadDevices(); maybeAutoConnect(); handler.removeCallbacks(ticker); handler.post(ticker);
    }
    @Override protected void onPause() { finishBleScan(false); handler.removeCallbacks(ticker); super.onPause(); }
}
