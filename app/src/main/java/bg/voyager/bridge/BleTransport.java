package bg.voyager.bridge;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.Context;
import android.os.Build;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.Arrays;

/** Text-stream GATT receiver; deliberately does not decode proprietary/HID reports. */
@SuppressLint("MissingPermission")
final class BleTransport implements AutoCloseable {
    private static final UUID CCCD = ProfileUuid.parse("2902");
    private static final UUID NUS = ProfileUuid.parse("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID NUS_TX = ProfileUuid.parse("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    private final UUID customService, customChar;
    private final CountDownLatch ready = new CountDownLatch(1);
    private final BlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(128);
    private static final byte[] END = new byte[0];
    private volatile BluetoothGatt gatt;
    private volatile BluetoothGattCharacteristic channel;
    private volatile boolean closed, subscribed, unsupported;
    private volatile String error;

    BleTransport(String service, String characteristic) {
        customService = service.isEmpty() ? null : ProfileUuid.parse(service);
        customChar = characteristic.isEmpty() ? null : ProfileUuid.parse(characteristic);
    }
    private void fail(String cause) {
        error = cause;
        ready.countDown();
        queue.clear();
        queue.offer(END);
    }
    private BluetoothGattCharacteristic find(BluetoothGatt g, UUID svc, UUID chr) {
        BluetoothGattService service = g.getService(svc);
        return service == null ? null : service.getCharacteristic(chr);
    }
    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            if (closed) return;
            if (status != BluetoothGatt.GATT_SUCCESS) { fail("GATT connection " + status); return; }
            if (state == BluetoothProfile.STATE_CONNECTED) {
                try { if (!g.discoverServices()) fail("Discovery failed"); }
                catch (RuntimeException e) { fail("Discovery failed"); }
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) fail("Disconnected");
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            if (closed) return;
            if (status != BluetoothGatt.GATT_SUCCESS) { fail("Discovery " + status); return; }
            try {
                BluetoothGattCharacteristic c;
                if (customService != null && customChar != null) c = find(g,customService,customChar);
                else {
                    c = find(g,NUS,NUS_TX);
                    if (c == null) c = find(g,ProfileUuid.parse("ffe0"),ProfileUuid.parse("ffe1"));
                }
                if (c == null || (c.getProperties() & (BluetoothGattCharacteristic.PROPERTY_NOTIFY |
                        BluetoothGattCharacteristic.PROPERTY_INDICATE)) == 0) {
                    unsupported = true; fail("Unsupported characteristic"); return;
                }
                BluetoothGattDescriptor d = c.getDescriptor(CCCD);
                if (d == null) { unsupported = true; fail("Missing CCCD"); return; }
                channel = c;
                if (!g.setCharacteristicNotification(c,true)) { fail("Notifications failed"); return; }
                byte[] bytes = (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                        ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
                if (Build.VERSION.SDK_INT >= 33) {
                    if (g.writeDescriptor(d,bytes) != BluetoothStatusCodes.SUCCESS) fail("CCCD write failed");
                } else {
                    d.setValue(bytes);
                    if (!g.writeDescriptor(d)) fail("CCCD write failed");
                }
            } catch (RuntimeException e) { fail("Subscription failed"); }
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            if (closed || !CCCD.equals(d.getUuid()) || d.getCharacteristic() != channel) return;
            if (status != BluetoothGatt.GATT_SUCCESS) { fail("CCCD " + status); return; }
            subscribed = true;
            ready.countDown();
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT < 33) data(c,c.getValue());
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            data(c,value);
        }
        private void data(BluetoothGattCharacteristic c, byte[] value) {
            if (closed || error != null || channel != c || value == null || value.length == 0) return;
            if (!queue.offer(Arrays.copyOf(value,value.length))) fail("Receive buffer overflow");
        }
    };
    void open(Context context, BluetoothDevice device) throws IOException, InterruptedException {
        if (closed) throw new IOException("Cancelled");
        BluetoothGatt candidate = device.connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE);
        gatt = candidate;
        if (closed) { if (candidate != null) candidate.close(); throw new IOException("Cancelled"); }
        if (candidate == null) throw new IOException("GATT unavailable");
        if (!ready.await(25,TimeUnit.SECONDS)) throw new IOException("GATT setup timed out");
        if (unsupported) throw new UnsupportedProfileException();
        if (error != null || closed || !subscribed) throw new IOException("GATT setup failed");
    }
    byte[] read() throws IOException, InterruptedException {
        byte[] value = queue.take();
        if (value == END || error != null || closed) throw new IOException("BLE disconnected");
        return value;
    }
    @Override public void close() {
        closed = true;
        ready.countDown();
        queue.clear(); queue.offer(END);
        BluetoothGatt old = gatt; gatt = null;
        if (old != null) {
            try { old.disconnect(); } catch (RuntimeException ignored) {}
            try { old.close(); } catch (RuntimeException ignored) {}
        }
    }
    static class UnsupportedProfileException extends IOException {}
}
