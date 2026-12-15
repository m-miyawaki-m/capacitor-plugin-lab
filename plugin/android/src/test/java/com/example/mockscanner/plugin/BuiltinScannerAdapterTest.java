package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.mockscanner.sdk.MockScannerSdk;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class BuiltinScannerAdapterTest {

    private RecordingEvents events;
    private BuiltinScannerAdapter adapter;

    @Before
    public void setUp() throws Exception {
        events = new RecordingEvents();
        adapter = new BuiltinScannerAdapter(new MockScannerSdk(new Random(1)), events);
        adapter.initialize("MOCK-LAB-0001");
    }

    @After
    public void tearDown() {
        adapter.close();
    }

    @Test
    public void sourceはbuiltin() {
        assertEquals("builtin", adapter.source());
    }

    @Test
    public void getVersionはSDKのバージョンを返す() {
        assertEquals("1.0.0", adapter.getVersion());
    }

    @Test
    public void ライセンスキーが不正ならE_LICENSE_INVALID() {
        BuiltinScannerAdapter fresh = new BuiltinScannerAdapter(new MockScannerSdk(), events);
        try {
            fresh.initialize("BLE-LAB-0001");
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_LICENSE_INVALID", e.getCode());
        }
    }

    @Test
    public void start後にscanningと小文字形式の結果が届く() throws Exception {
        adapter.start(new ScanRequest(100, 0.0, 0.0));
        assertTrue(events.firstResult.await(3, TimeUnit.SECONDS));
        assertEquals("builtin:scanning", events.states.get(0));
        ScanResultDto r = events.results.get(0);
        assertTrue(r.getFormat().matches("qr|ean13|code128"));
        assertEquals("builtin", r.getSource());
        assertNull(r.getDeviceId());
        assertTrue(adapter.isScanning());
    }

    @Test
    public void errorRate1ならE_SENSOR_TIMEOUTが届く() throws Exception {
        adapter.start(new ScanRequest(100, 1.0, 0.0));
        assertTrue(events.firstError.await(3, TimeUnit.SECONDS));
        assertEquals("E_SENSOR_TIMEOUT", events.errorCodes.get(0));
    }

    @Test
    public void 不正な間隔はE_INVALID_ARGUMENTになる() {
        try {
            adapter.start(new ScanRequest(50, 0.1, 0.0));
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_INVALID_ARGUMENT", e.getCode());
        }
        assertFalse(adapter.isScanning());
    }

    @Test
    public void 未初期化のSDKではE_NOT_INITIALIZEDになる() {
        BuiltinScannerAdapter fresh = new BuiltinScannerAdapter(new MockScannerSdk(), events);
        try {
            fresh.start(new ScanRequest(1000, 0.1, 0.0));
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_NOT_INITIALIZED", e.getCode());
        }
    }

    @Test
    public void stopは読み取っていなければ何もしない() {
        adapter.stop();
        assertTrue(events.states.isEmpty());
    }

    @Test
    public void pauseでstoppedが届く() throws Exception {
        adapter.start(new ScanRequest(100, 0.0, 0.0));
        adapter.pause();
        assertEquals("builtin:stopped", events.lastState());
        assertFalse(adapter.isScanning());
    }
}
