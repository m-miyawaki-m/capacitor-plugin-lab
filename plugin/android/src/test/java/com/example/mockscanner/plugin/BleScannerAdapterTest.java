package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.mockble.sdk.MockBleCameraSdk;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class BleScannerAdapterTest {

    private static final String DEVICE = "AA:BB:CC:00:00:01";

    private RecordingEvents events;
    private BleScannerAdapter adapter;

    @Before
    public void setUp() throws Exception {
        events = new RecordingEvents();
        adapter = new BleScannerAdapter(new MockBleCameraSdk(new Random(1), 20), events);
        adapter.initialize("BLE-LAB-0001");
    }

    @After
    public void tearDown() {
        adapter.close();
    }

    private void connect() throws Exception {
        adapter.connect(DEVICE);
        assertTrue(events.connected.await(3, TimeUnit.SECONDS));
    }

    @Test
    public void sourceはexternal() {
        assertEquals("external", adapter.source());
        assertEquals("2.0.0", adapter.getVersion());
    }

    @Test
    public void 端末カメラのキーではE_LICENSE_INVALID() {
        BleScannerAdapter fresh = new BleScannerAdapter(new MockBleCameraSdk(), events);
        try {
            fresh.initialize("MOCK-LAB-0001");
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_LICENSE_INVALID", e.getCode());
        }
    }

    @Test
    public void 探すと見つかったカメラがDTOで届く() throws Exception {
        adapter.startDiscovery();
        assertTrue(events.discoveryFinished.await(3, TimeUnit.SECONDS));
        assertEquals(3, events.devices.size());
        assertEquals(DEVICE, events.devices.get(0).getDeviceId());
    }

    @Test
    public void 接続するとconnectingのあとconnectedが届く() throws Exception {
        connect();
        assertEquals(Arrays.asList("connecting", "connected"), events.connections);
        assertTrue(adapter.isConnected());
        assertEquals(DEVICE, adapter.getConnectedDeviceId());
    }

    @Test
    public void deviceIdが空ならE_INVALID_ARGUMENT() {
        try {
            adapter.connect("");
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_INVALID_ARGUMENT", e.getCode());
        }
    }

    @Test
    public void 知らないカメラはE_DEVICE_NOT_FOUND() {
        try {
            adapter.connect("00:00:00:00:00:00");
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_DEVICE_NOT_FOUND", e.getCode());
        }
    }

    @Test
    public void 未接続で読み取るとE_NOT_CONNECTED() {
        try {
            adapter.start(new ScanRequest(100, 0, 0));
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_NOT_CONNECTED", e.getCode());
        }
    }

    @Test
    public void 読み取ると共通の形の結果がdeviceId付きで届く() throws Exception {
        connect();
        adapter.start(new ScanRequest(100, 0, 0));
        assertTrue(events.firstResult.await(3, TimeUnit.SECONDS));
        ScanResultDto r = events.results.get(0);
        assertEquals("external", r.getSource());
        assertEquals(DEVICE, r.getDeviceId());
        assertTrue(r.getFormat().matches("qr|ean13|code128|datamatrix"));
        assertEquals("external:scanning", events.states.get(0));
    }

    @Test
    public void 読み取りの一時的な失敗は端末カメラと同じE_SENSOR_TIMEOUTになる() throws Exception {
        connect();
        adapter.start(new ScanRequest(100, 1, 0));
        assertTrue(events.firstError.await(3, TimeUnit.SECONDS));
        assertEquals("E_SENSOR_TIMEOUT", events.errorCodes.get(0));
    }

    @Test
    public void 電波が切れるとstoppedとdisconnected_linkLostが届く() throws Exception {
        connect();
        adapter.start(new ScanRequest(100, 0, 1));
        assertTrue(events.disconnected.await(3, TimeUnit.SECONDS));
        assertEquals("external:stopped", events.lastState());
        assertEquals("disconnected:linkLost", events.connections.get(events.connections.size() - 1));
        assertFalse(adapter.isConnected());
        assertNull(adapter.getConnectedDeviceId());
    }

    @Test
    public void pauseは読み取りを止めるが接続は保つ() throws Exception {
        connect();
        adapter.start(new ScanRequest(100, 0, 0));
        adapter.pause();
        assertFalse(adapter.isScanning());
        assertTrue(adapter.isConnected());
    }

    @Test
    public void closeは切断しdisconnected_requestedが届く() throws Exception {
        connect();
        adapter.close();
        assertEquals("disconnected:requested", events.connections.get(events.connections.size() - 1));
        assertFalse(adapter.isConnected());
    }
}
