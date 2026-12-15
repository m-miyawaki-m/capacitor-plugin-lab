package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.mockble.sdk.MockBleCameraSdk;
import com.example.mockscanner.sdk.MockScannerSdk;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class ScannerSessionTest {

    private RecordingEvents events;
    private BuiltinScannerAdapter builtin;
    private BleScannerAdapter external;
    private ScannerSession session;

    @Before
    public void setUp() throws Exception {
        events = new RecordingEvents();
        builtin = new BuiltinScannerAdapter(new MockScannerSdk(new Random(1)), events);
        external = new BleScannerAdapter(new MockBleCameraSdk(new Random(1), 20), events);
        builtin.initialize("MOCK-LAB-0001");
        external.initialize("BLE-LAB-0001");
        session = new ScannerSession(builtin, external);
    }

    @After
    public void tearDown() {
        session.close();
    }

    private void connectExternal() throws Exception {
        external.connect("AA:BB:CC:00:00:01");
        assertTrue(events.connected.await(3, TimeUnit.SECONDS));
    }

    @Test
    public void 知らないsourceはE_INVALID_SOURCE() {
        try {
            session.start("usb", new ScanRequest(100, 0, 0));
            fail("SourceAdapterException が投げられること");
        } catch (SourceAdapterException e) {
            assertEquals("E_INVALID_SOURCE", e.getCode());
        }
    }

    @Test
    public void 外部カメラで始めると端末カメラは先に止まる() throws Exception {
        connectExternal();
        session.start("builtin", new ScanRequest(100, 0, 0));
        assertEquals("builtin", session.activeSource());

        session.start("external", new ScanRequest(100, 0, 0));
        assertFalse(builtin.isScanning());
        assertTrue(external.isScanning());
        assertEquals("external", session.activeSource());
        // 止める → 始めるの順で届く
        assertEquals("builtin:stopped", events.states.get(1));
        assertEquals("external:scanning", events.states.get(2));
    }

    @Test
    public void stopはどちらのカメラでも止める() throws Exception {
        session.start("builtin", new ScanRequest(100, 0, 0));
        session.stop();
        assertNull(session.activeSource());
    }

    @Test
    public void pauseは読み取りを止めるが外部カメラの接続は保つ() throws Exception {
        connectExternal();
        session.start("external", new ScanRequest(100, 0, 0));
        session.pause();
        assertNull(session.activeSource());
        assertTrue(external.isConnected());
    }

    @Test
    public void closeは外部カメラを切断する() throws Exception {
        connectExternal();
        session.close();
        assertFalse(external.isConnected());
    }
}
