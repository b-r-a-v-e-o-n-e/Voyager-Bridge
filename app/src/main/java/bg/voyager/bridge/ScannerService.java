package bg.voyager.bridge;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@android.annotation.SuppressLint("MissingPermission")
public final class ScannerService extends Service {
    static final String PREFS = "bridge", START = "bg.voyager.START", STOP = "bg.voyager.STOP";
    static final String CHANNEL = "scanner_connection";
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private static final class Status {
        final int id; final Object[] args;
        Status(int id,Object... args) { this.id=id; this.args=args; }
    }
    private static volatile Status status = new Status(R.string.stopped);
    static String statusText(Context context) {
        Status s = status;
        return LocaleSupport.text(context,s.id,s.args);
    }
    static volatile boolean running = false;
    static final AtomicInteger received = new AtomicInteger(), inserted = new AtomicInteger();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Session active;
    private SharedPreferences prefs;
    private NotificationManager notifications;

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        notifications = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, LocaleSupport.text(this,R.string.channel),
                NotificationManager.IMPORTANCE_LOW);
        notifications.createNotificationChannel(channel);
        prefs.registerOnSharedPreferenceChangeListener(languageListener);
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener languageListener = (p,key) -> {
        if ("language".equals(key) && running) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,LocaleSupport.text(this,R.string.channel),
                    NotificationManager.IMPORTANCE_LOW);
            notifications.createNotificationChannel(channel);
            notifications.notify(23,notification(statusText(this)));
        }
    };
    private Notification notification(String s) {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, ScannerService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("Voyager Bridge").setContentText(s).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, LocaleSupport.text(this,R.string.stop), stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            prefs.edit().putBoolean("enabled",false).apply();
            stopSelf(); return START_NOT_STICKY;
        }
        String address = prefs.getString("address", "");
        if (!prefs.getBoolean("enabled",true) || address.isEmpty() || (Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED)) {
            stopSelf(); return START_NOT_STICKY;
        }
        try {
            status = new Status(R.string.connecting);
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(23, notification(statusText(this)), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(23, notification(statusText(this)));
        } catch (RuntimeException e) {
            status = new Status(R.string.service_error,e.getClass().getSimpleName());
            stopSelf(); return START_NOT_STICKY;
        }
        running = true;
        Session old = active;
        if (old != null) old.cancel();
        Session fresh = new Session(address);
        active = fresh;
        fresh.thread = new Thread(fresh, "Voyager-Scanner");
        fresh.thread.start();
        return START_STICKY;
    }
    private void update(Session session, int id,Object... args) {
        main.post(() -> {
            if (active != session || session.cancelled) return;
            status = new Status(id,args);
            notifications.notify(23, notification(statusText(this)));
        });
    }
    private void submit(Session session, String barcode) {
        main.post(() -> {
            if (active != session || session.cancelled) return;
            received.incrementAndGet();
            String suffix = prefs.getString("suffix", "ENTER");
            try {
                if (ScannerInput.deliver(this,prefs.getString("input_mode","AUTO"),barcode,suffix))
                    inserted.incrementAndGet();
            } catch (RuntimeException ignored) {
                // A failed input must not terminate the shared Bluetooth transport.
            }
        });
    }

    private final class Session implements Runnable {
        final String address, mode, sppUuid, bleService, bleChar;
        volatile boolean cancelled;
        volatile BluetoothSocket socket;
        volatile BleTransport ble;
        Thread thread;
        Session(String address) {
            this.address = address;
            mode = prefs.getString("mode","SPP");
            sppUuid = prefs.getString("spp_uuid","");
            bleService = prefs.getString("ble_service","");
            bleChar = prefs.getString("ble_char","");
        }
        void cancel() {
            cancelled = true;
            close(socket);
            BleTransport link=ble;
            if (link != null) link.close();
            if (thread != null) thread.interrupt();
        }
        private BluetoothSocket connect(BluetoothDevice device, boolean secure) throws IOException {
            UUID uuid = sppUuid.isEmpty() ? SPP : ProfileUuid.parse(sppUuid);
            BluetoothSocket candidate = secure
                    ? device.createRfcommSocketToServiceRecord(uuid)
                    : device.createInsecureRfcommSocketToServiceRecord(uuid);
            socket = candidate;
            if (cancelled) { close(candidate); throw new IOException("Cancelled"); }
            try {
                candidate.connect();
                return candidate;
            } catch (IOException | RuntimeException e) {
                close(candidate); throw e;
            }
        }
        @Override public void run() {
            while (!cancelled) {
                try {
                    BluetoothManager manager = getSystemService(BluetoothManager.class);
                    BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
                    if (adapter == null || !adapter.isEnabled()) update(this,R.string.bt_off);
                    else {
                        BluetoothDevice device = adapter.getRemoteDevice(address);
                        if ("BLE".equals(mode)) {
                            update(this,R.string.connecting);
                            BleTransport link = new BleTransport(bleService,bleChar);
                            ble = link;
                            if (cancelled) break;
                            link.open(ScannerService.this,device);
                            if (cancelled) break;
                            update(this,R.string.connected,address);
                            try (Framing frames = new Framing(this)) {
                                while (!cancelled) {
                                    byte[] buf = link.read();
                                    frames.accept(buf,buf.length);
                                }
                            }
                        } else if (device.getBondState() != BluetoothDevice.BOND_BONDED) {
                            update(this,R.string.not_paired);
                        } else {
                            update(this,R.string.connecting);
                            BluetoothSocket connected;
                            try {
                                connected = connect(device, true);
                            } catch (IOException e) {
                                if (cancelled || !prefs.getBoolean("insecure", false)) throw e;
                                connected = connect(device, false);
                            }
                            if (cancelled) { close(connected); break; }
                            update(this,R.string.connected,address);
                            try (Framing frames = new Framing(this)) {
                                byte[] buf = new byte[1024];
                                InputStream input = connected.getInputStream();
                                int n;
                                while (!cancelled && (n=input.read(buf)) != -1) if (n>0) frames.accept(buf,n);
                            }
                            if (!cancelled) update(this,R.string.disconnected);
                        }
                    }
                } catch (BleTransport.UnsupportedProfileException e) {
                    update(this,R.string.ble_unsupported);
                } catch (SecurityException e) {
                    update(this,R.string.permission);
                } catch (InterruptedException e) {
                    break;
                } catch (IOException | RuntimeException e) {
                    update(this,prefs.getBoolean("reconnect",true)?R.string.retry:R.string.failed);
                } finally {
                    close(socket); socket = null;
                    BleTransport link=ble; ble=null;
                    if (link != null) link.close();
                }
                if (!cancelled && !prefs.getBoolean("reconnect", true)) {
                    main.post(() -> { if (active == this) {
                        prefs.edit().putBoolean("enabled",false).apply(); stopSelf();
                    }});
                    return;
                }
                try { Thread.sleep(3000); }
                catch (InterruptedException e) { break; }
            }
        }
    }
    private final class Framing implements AutoCloseable {
        private final Session session;
        private final BarcodeFramer framer;
        private final ScheduledExecutorService timer;
        private ScheduledFuture<?> pending;
        private long generation;
        Framing(Session session) {
            this.session=session;
            framer=new BarcodeFramer(code -> submit(session,code),prefs.getBoolean("tab_separator",false));
            timer=prefs.getBoolean("idle",false)?Executors.newSingleThreadScheduledExecutor():null;
        }
        synchronized void accept(byte[] bytes,int count) {
            long tick=++generation;
            if (pending!=null) pending.cancel(false);
            framer.accept(bytes,count);
            if (timer!=null) pending=timer.schedule(() -> {
                synchronized (Framing.this) {
                    if (!session.cancelled && generation==tick) framer.finish();
                }
            },250,TimeUnit.MILLISECONDS);
        }
        @Override public synchronized void close() {
            generation++;
            if (pending!=null) pending.cancel(false);
            framer.clear();
            if (timer!=null) timer.shutdownNow();
        }
    }
    private static void close(BluetoothSocket s) {
        if (s != null) try { s.close(); } catch (IOException ignored) {}
    }
    @Override public void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(languageListener);
        Session s = active; active = null;
        if (s != null) s.cancel();
        running = false; status = new Status(R.string.stopped);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
