package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.mockscanner.sdk.MockScannerSdk;
import com.example.mockscanner.sdk.ScannerException;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class ScannerSdkAdapterTest {

    /** アダプターが送るイベントを記録する偽物。 */
    static final class RecordingEvents implements ScannerEvents {
        final List<ScanResultDto> results = new CopyOnWriteArrayList<>();
        final List<String> errorCodes = new CopyOnWriteArrayList<>();
        final List<String> states = new CopyOnWriteArrayList<>();
        final CountDownLatch firstResult = new CountDownLatch(1);
        final CountDownLatch firstError = new CountDownLatch(1);

        @Override
        public void onResult(ScanResultDto r) {
            results.add(r);
            firstResult.countDown();
        }

        @Override
        public void onError(String code, String message) {
            errorCodes.add(code);
            firstError.countDown();
        }

        @Override
        public void onStateChange(String state) {
            states.add(state);
        }
    }

    private RecordingEvents events;
    private ScannerSdkAdapter adapter;

    @Before
    public void setUp() throws Exception {
        events = new RecordingEvents();
        adapter = new ScannerSdkAdapter(new MockScannerSdk(new Random(1)), events);
        adapter.initialize("MOCK-LAB-0001");
    }

    @After
    public void tearDown() {
        adapter.stop();
    }

    @Test
    public void getVersionはSDKのバージョンを返す() {
        assertEquals("1.0.0", adapter.getVersion());
    }

    @Test
    public void start後にscanningと小文字形式の結果が届く() throws Exception {
        adapter.start(100, 0.0);
        assertTrue(events.firstResult.await(3, TimeUnit.SECONDS));
        assertEquals("scanning", events.states.get(0));
        assertTrue(events.results.get(0).getFormat().matches("qr|ean13|code128"));
        assertTrue(adapter.isScanning());
    }

    @Test
    public void errorRate1ならE_SENSOR_TIMEOUTが届く() throws Exception {
        adapter.start(100, 1.0);
        assertTrue(events.firstError.await(3, TimeUnit.SECONDS));
        assertEquals("E_SENSOR_TIMEOUT", events.errorCodes.get(0));
    }

    @Test
    public void 不正な間隔はE_INVALID_ARGUMENTのScannerExceptionになる() {
        try {
            adapter.start(50, 0.1);
            fail("ScannerException が投げられること");
        } catch (ScannerException e) {
            assertEquals("E_INVALID_ARGUMENT", e.getCode());
        }
        assertFalse(adapter.isScanning());
    }

    @Test
    public void 未初期化のSDKではE_NOT_INITIALIZEDになる() {
        ScannerSdkAdapter fresh = new ScannerSdkAdapter(new MockScannerSdk(), events);
        try {
            fresh.start(1000, 0.1);
            fail("ScannerException が投げられること");
        } catch (ScannerException e) {
            assertEquals("E_NOT_INITIALIZED", e.getCode());
        }
    }

    @Test
    public void stopは読み取っていなければ何もしない() {
        adapter.stop();
        assertTrue(events.states.isEmpty());
    }

    @Test
    public void stopでstoppedが届く() throws Exception {
        adapter.start(100, 0.0);
        adapter.stop();
        assertEquals("stopped", events.states.get(events.states.size() - 1));
        assertFalse(adapter.isScanning());
    }
}
