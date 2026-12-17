package bg.voyager.bridge;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.*;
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
    private Spinner devices;
    private TextView status, keyboardStatus;
    private final ArrayList<BluetoothDevice> paired = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int REQUEST_PERMISSIONS = 42;
    private final Runnable ticker = new Runnable() {
        @Override public void run() { refreshStatus(); handler.postDelayed(this, 750); }
    };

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
        label("Honeywell 1202g  ·  Bluetooth Classic / SPP", 14, false);
        section("1. Bluetooth скенер");
        status = label("Спрян", 16, true);
        devices = new Spinner(this);
        layout.addView(devices, new LinearLayout.LayoutParams(-1, dp(52)));
        button("Обнови сдвоените устройства", this::requestAndLoad);
        button("Bluetooth настройки", () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        LinearLayout connectionRow = new LinearLayout(this);
        layout.addView(connectionRow);
        Button connect = makeButton("Свържи", this::connect);
        Button disconnect = makeButton("Спри", () -> {
            stopService(new Intent(this, ScannerService.class));
            refreshStatus();
        });
        connectionRow.addView(connect,new LinearLayout.LayoutParams(0,dp(52),1));
        connectionRow.addView(disconnect,new LinearLayout.LayoutParams(0,dp(52),1));
        toggle("Автоматично повторно свързване", "reconnect", true);
        toggle("Разделяне при пауза 250 ms (ако няма CR/LF)", "idle", false);
        toggle("Разреши резервна несигурна RFCOMM връзка", "insecure", false);

        section("2. Въвеждане");
        RadioGroup suffix = new RadioGroup(this);
        suffix.setOrientation(RadioGroup.HORIZONTAL);
        String[] suffixes = {"NONE","ENTER","TAB"};
        String[] labels = {"Без", "ENTER", "TAB"};
        for (int i=0;i<3;i++) {
            RadioButton radio = new RadioButton(this);
            radio.setText(labels[i]); radio.setId(100+i); suffix.addView(radio);
            if (suffixes[i].equals(prefs.getString("suffix","ENTER"))) suffix.check(100+i);
        }
        label("След всеки баркод:", 14, false);
        layout.addView(suffix);
        suffix.setOnCheckedChangeListener((group,id) -> {
            if (id >= 100 && id <= 102) prefs.edit().putString("suffix",suffixes[id-100]).apply();
        });
        keyboardStatus = label("", 14, false);
        button("Активирай Voyager клавиатурата", () ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button("Избери активна клавиатура", () ->
                getSystemService(InputMethodManager.class).showInputMethodPicker());

        section("3. Тест");
        label("Избери Voyager като активна клавиатура, докосни полето и сканирай.",14,false);
        EditText test = new EditText(this);
        test.setHint("Сканирай баркод тук");
        test.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        test.setMinLines(3);
        test.setGravity(Gravity.TOP | Gravity.START);
        layout.addView(test,new LinearLayout.LayoutParams(-1,dp(112)));
        button("Изчисти тестовото поле", () -> test.setText(""));
        label("Кодовете не се съхраняват. Разкачването на Serial Bluetooth Terminal е необходимо преди свързване.",13,false);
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
        if (code == REQUEST_PERMISSIONS) loadDevices();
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
        if (names.isEmpty()) names.add("Няма сдвоени устройства");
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
    private void connect() {
        if (!canConnect()) { requestAndLoad(); return; }
        int pos = devices.getSelectedItemPosition();
        if (pos<0 || pos>=paired.size()) {
            Toast.makeText(this,"Сдвои скенера в Bluetooth настройките и обнови списъка.",Toast.LENGTH_LONG).show();
            return;
        }
        prefs.edit().putString("address",paired.get(pos).getAddress()).apply();
        try {
            startForegroundService(new Intent(this,ScannerService.class).setAction(ScannerService.START));
        } catch (RuntimeException e) {
            Toast.makeText(this,"Услугата не стартира: "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show();
        }
    }
    private void refreshStatus() {
        status.setText(ScannerService.status+"\nПолучени: "+ScannerService.received.get()+
                "  ·  Въведени: "+ScannerService.inserted.get());
        String current = Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
        keyboardStatus.setText(current != null && current.startsWith(getPackageName()+"/")
                ? "Voyager клавиатурата е активна" : "Voyager клавиатурата не е активна");
    }
    @Override protected void onResume() {
        super.onResume(); loadDevices(); handler.removeCallbacks(ticker); handler.post(ticker);
    }
    @Override protected void onPause() { handler.removeCallbacks(ticker); super.onPause(); }
}
