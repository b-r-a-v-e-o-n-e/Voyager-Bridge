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
    static volatile String status = "Спрян";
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
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Bluetooth скенер",
                NotificationManager.IMPORTANCE_LOW);
        notifications.createNotificationChannel(channel);
    }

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
                .addAction(new Notification.Action.Builder(null, "Спри", stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String address = prefs.getString("address", "");
        if (address.isEmpty() || (Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED)) {
            stopSelf(); return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(23, notification("Свързване…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(23, notification("Свързване…"));
        } catch (RuntimeException e) {
            status = "Не може да стартира услугата: " + e.getClass().getSimpleName();
            stopSelf(); return START_NOT_STICKY;
        }
        running = true;
        Session old = active;
        if (old != null) old.cancel();
        Session fresh = new Session(address);
        active = fresh;
        fresh.thread = new Thread(fresh, "Voyager-SPP");
        fresh.thread.start();
        return START_STICKY;
    }

    private void update(Session session, String value) {
        main.post(() -> {
            if (active != session || session.cancelled) return;
            status = value;
            notifications.notify(23, notification(value));
        });
    }

    private void submit(Session session, String barcode) {
        main.post(() -> {
            if (active != session || session.cancelled) return;
            received.incrementAndGet();
            String suffix = prefs.getString("suffix", "ENTER");
            if (ScannerKeyboard.deliver(barcode, suffix)) inserted.incrementAndGet();
        });
    }

    private final class Session implements Runnable {
        final String address;
        volatile boolean cancelled;
        volatile BluetoothSocket socket;
        Thread thread;
        Session(String address) { this.address = address; }
        void cancel() {
            cancelled = true;
            close(socket);
            if (thread != null) thread.interrupt();
        }
        private BluetoothSocket connect(BluetoothDevice device, boolean secure) throws IOException {
            BluetoothSocket candidate = secure
                    ? device.createRfcommSocketToServiceRecord(SPP)
                    : device.createInsecureRfcommSocketToServiceRecord(SPP);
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
                    if (adapter == null || !adapter.isEnabled()) {
                        update(this, "Bluetooth е изключен");
                    } else {
                        BluetoothDevice device = adapter.getRemoteDevice(address);
                        if (device.getBondState() != BluetoothDevice.BOND_BONDED) {
                            update(this, "Скенерът не е сдвоен");
                        } else {
                            update(this, "Свързване със скенера…");
                            BluetoothSocket connected;
                            try {
                                connected = connect(device, true);
                            } catch (IOException e) {
                                if (cancelled || !prefs.getBoolean("insecure", false)) throw e;
                                connected = connect(device, false);
                            }
                            if (cancelled) { close(connected); break; }
                            update(this, "Свързан: " + address);
                            read(connected.getInputStream());
                            if (!cancelled) update(this, "Връзката е прекъсната");
                        }
                    }
                } catch (SecurityException e) {
                    update(this, "Липсва Bluetooth разрешение");
                } catch (IOException | RuntimeException e) {
                    update(this, "Няма връзка; нов опит след 3 сек.");
                } finally {
                    close(socket); socket = null;
                }
                if (!cancelled && !prefs.getBoolean("reconnect", true)) {
                    main.post(() -> { if (active == this) stopSelf(); });
                    return;
                }
                try { Thread.sleep(3000); }
                catch (InterruptedException e) { break; }
            }
        }
        private void read(InputStream input) throws IOException {
            BarcodeFramer framer = new BarcodeFramer(code -> submit(this, code));
            int idle = prefs.getBoolean("idle", false) ? 250 : 0;
            ScheduledExecutorService timer = idle > 0 ? Executors.newSingleThreadScheduledExecutor() : null;
            ScheduledFuture<?> pending = null;
            Object guard = new Object();
            final long[] generation = {0};
            byte[] buf = new byte[1024];
            try {
                int n;
                while (!cancelled && (n = input.read(buf)) != -1) {
                    if (n == 0) continue;
                    synchronized (guard) {
                        long tick = ++generation[0];
                        if (pending != null) pending.cancel(false);
                        framer.accept(buf, n);
                        if (timer != null) pending = timer.schedule(() -> {
                            synchronized (guard) {
                                if (!cancelled && generation[0] == tick) framer.finish();
                            }
                        }, idle, TimeUnit.MILLISECONDS);
                    }
                }
            } finally {
                synchronized (guard) {
                    generation[0]++;
                    if (pending != null) pending.cancel(false);
                    framer.clear();
                }
                if (timer != null) timer.shutdownNow();
            }
        }
    }
    private static void close(BluetoothSocket s) {
        if (s != null) try { s.close(); } catch (IOException ignored) {}
    }
    @Override public void onDestroy() {
        Session s = active; active = null;
        if (s != null) s.cancel();
        running = false; status = "Спрян";
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
