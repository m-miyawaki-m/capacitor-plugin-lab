package com.example.mockscanner.sdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MockScannerSdkTest {

    private static final String VALID_KEY = "MOCK-LAB-0001";

    /** コールバックを記録し、指定件数に達するまで待てるリスナー。 */
    static final class RecordingListener implements ScanListener {
        final List<ScanResult> results = new CopyOnWriteArrayList<>();
        final List<ScanError> errors = new CopyOnWriteArrayList<>();
        final List<ScannerState> states = new CopyOnWriteArrayList<>();
        private final CountDownLatch resultLatch;
        private final CountDownLatch errorLatch;

        RecordingListener(int expectedResults, int expectedErrors) {
            resultLatch = new CountDownLatch(expectedResults);
            errorLatch = new CountDownLatch(expectedErrors);
        }

        @Override
        public void onScanned(ScanResult r) {
            results.add(r);
            resultLatch.countDown();
        }

        @Override
        public void onError(ScanError e) {
            errors.add(e);
            errorLatch.countDown();
        }

        @Override
        public void onStateChanged(ScannerState s) {
            states.add(s);
        }

        boolean awaitResults() throws InterruptedException {
            return resultLatch.await(3, TimeUnit.SECONDS);
        }

        boolean awaitErrors() throws InterruptedException {
            return errorLatch.await(3, TimeUnit.SECONDS);
        }
    }

    private MockScannerSdk sdk;

    @AfterEach
    void tearDown() {
        if (sdk != null) {
            sdk.stopScan();
        }
    }

    private MockScannerSdk initializedSdk(Random random) throws ScannerException {
        sdk = new MockScannerSdk(random);
        sdk.initialize(VALID_KEY);
        return sdk;
    }

    @Test
    void getVersionは1_0_0() {
        assertEquals("1.0.0", new MockScannerSdk().getVersion());
    }

    @Test
    void getPackagingはjarでビルドしたときjarを返す() {
        // 同じソースを aar としてもビルドする。どちらが使われているかを実行時に見分けるための目印。
        assertEquals("jar", new MockScannerSdk().getPackaging());
    }

    @Test
    void initializeは空白キーでE_LICENSE_INVALID() {
        ScannerException e = assertThrows(ScannerException.class, () -> new MockScannerSdk().initialize("  "));
        assertEquals("E_LICENSE_INVALID", e.getCode());
        ScannerException nullKey = assertThrows(ScannerException.class, () -> new MockScannerSdk().initialize(null));
        assertEquals("E_LICENSE_INVALID", nullKey.getCode());
    }

    @Test
    void initializeはMOCKで始まらないキーでE_LICENSE_INVALID() {
        ScannerException e = assertThrows(ScannerException.class, () -> new MockScannerSdk().initialize("ABC-0001"));
        assertEquals("E_LICENSE_INVALID", e.getCode());
    }

    @Test
    void initializeは正しいキーでisInitializedがtrue() throws Exception {
        MockScannerSdk s = new MockScannerSdk();
        assertFalse(s.isInitialized());
        s.initialize(VALID_KEY);
        assertTrue(s.isInitialized());
    }

    @Test
    void 未初期化でstartScanするとE_NOT_INITIALIZED() {
        sdk = new MockScannerSdk();
        ScannerException e = assertThrows(
            ScannerException.class,
            () -> sdk.startScan(ScanConfig.defaults(), new RecordingListener(0, 0))
        );
        assertEquals("E_NOT_INITIALIZED", e.getCode());
        assertFalse(sdk.isScanning());
    }

    @Test
    void startScanでSCANNINGになりerrorRate0なら結果が3回以上届く() throws Exception {
        initializedSdk(new Random(7));
        RecordingListener listener = new RecordingListener(3, 0);
        sdk.startScan(new ScanConfig(100, 0.0), listener);

        assertTrue(sdk.isScanning());
        assertTrue(listener.awaitResults(), "3 件の結果が 3 秒以内に届くこと");
        assertEquals(ScannerState.SCANNING, listener.states.get(0));
        assertTrue(listener.errors.isEmpty());
    }

    @Test
    void errorRate1なら結果は来ずE_SENSOR_TIMEOUTが届き読み取りは続く() throws Exception {
        initializedSdk(new Random(7));
        RecordingListener listener = new RecordingListener(0, 2);
        sdk.startScan(new ScanConfig(100, 1.0), listener);

        assertTrue(listener.awaitErrors(), "2 件のエラーが届くこと");
        assertTrue(listener.results.isEmpty());
        assertEquals("E_SENSOR_TIMEOUT", listener.errors.get(0).getCode());
        assertFalse(listener.errors.get(0).getMessage().isEmpty());
        assertTrue(sdk.isScanning(), "エラーでは止まらない");
    }

    @Test
    void 読み取り中にstartScanするとE_ALREADY_SCANNING() throws Exception {
        initializedSdk(new Random(7));
        sdk.startScan(new ScanConfig(100, 0.0), new RecordingListener(0, 0));
        ScannerException e = assertThrows(
            ScannerException.class,
            () -> sdk.startScan(new ScanConfig(100, 0.0), new RecordingListener(0, 0))
        );
        assertEquals("E_ALREADY_SCANNING", e.getCode());
    }

    @Test
    void stopScanでSTOPPEDになりその後は結果が来ない() throws Exception {
        initializedSdk(new Random(7));
        RecordingListener listener = new RecordingListener(1, 0);
        sdk.startScan(new ScanConfig(100, 0.0), listener);
        assertTrue(listener.awaitResults());

        sdk.stopScan();
        assertFalse(sdk.isScanning());
        assertEquals(ScannerState.STOPPED, listener.states.get(listener.states.size() - 1));

        int countAfterStop = listener.results.size();
        Thread.sleep(300);
        assertEquals(countAfterStop, listener.results.size());
    }

    @Test
    void 結果を通知している最中にstopScanされてもSTOPPEDは最後に届く() throws Exception {
        initializedSdk(new Random(7));
        List<String> events = new CopyOnWriteArrayList<>();
        CountDownLatch stopped = new CountDownLatch(1);
        sdk.startScan(new ScanConfig(100, 0.0), new ScanListener() {
            private boolean first = true;

            @Override
            public void onScanned(ScanResult r) {
                if (first) {
                    first = false;
                    // 結果の通知中に、別のスレッド（onPause など）から停止される状況を作る。
                    new Thread(() -> {
                        sdk.stopScan();
                        stopped.countDown();
                    }).start();
                    long until = System.currentTimeMillis() + 300;
                    while (System.currentTimeMillis() < until) {
                        Thread.onSpinWait();
                    }
                }
                events.add("result");
            }

            @Override
            public void onError(ScanError e) {
                events.add("error");
            }

            @Override
            public void onStateChanged(ScannerState s) {
                events.add(s.name());
            }
        });

        assertTrue(stopped.await(3, TimeUnit.SECONDS));
        Thread.sleep(300);
        // 守りたいのは「STOPPED が最後で、その後に何も届かない」こと。
        // 通知中にたまった分の結果（固定間隔の追いつき）が STOPPED の前に何件か届くのはよい。
        assertEquals("SCANNING", events.get(0));
        assertEquals("STOPPED", events.get(events.size() - 1));
        assertEquals(1, events.stream().filter("STOPPED"::equals).count());
        assertTrue(events.subList(1, events.size() - 1).stream().allMatch("result"::equals));
        assertTrue(events.size() >= 3);
    }

    @Test
    void 読み取っていないときのstopScanは何もしない() throws Exception {
        initializedSdk(new Random(7));
        RecordingListener listener = new RecordingListener(0, 0);
        sdk.stopScan();
        assertFalse(sdk.isScanning());
        assertTrue(listener.states.isEmpty());
    }

    @Test
    void 停止後にもう一度開始できる() throws Exception {
        initializedSdk(new Random(7));
        sdk.startScan(new ScanConfig(100, 0.0), new RecordingListener(0, 0));
        sdk.stopScan();
        RecordingListener second = new RecordingListener(1, 0);
        sdk.startScan(new ScanConfig(100, 0.0), second);
        assertTrue(second.awaitResults());
    }

    @Test
    void 値の形は形式ごとに決まっている() throws Exception {
        initializedSdk(new Random(42));
        RecordingListener listener = new RecordingListener(15, 0);
        sdk.startScan(new ScanConfig(100, 0.0), listener);
        assertTrue(listener.awaitResults());
        sdk.stopScan();

        for (ScanResult r : listener.results) {
            String v = r.getRawValue();
            switch (r.getFormat()) {
                case QR_CODE -> assertTrue(v.matches("[A-Z0-9]{8}"), v);
                case EAN_13 -> assertTrue(v.matches("\\d{13}"), v);
                case CODE_128 -> assertTrue(v.matches("LAB-\\d{6}"), v);
            }
            assertTrue(r.getTimestampMillis() > 0);
        }
    }
}
