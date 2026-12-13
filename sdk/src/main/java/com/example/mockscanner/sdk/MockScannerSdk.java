package com.example.mockscanner.sdk;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * カメラで読み取る SDK の代役。
 * カメラは使わず、一定間隔で乱数から読み取り結果を作って ScanListener に流し続ける。
 * コールバックは SDK のロックを持ったまま呼ぶので、コールバックの中から stopScan などを呼んで待ち合わせないこと。
 */
public final class MockScannerSdk {

    public static final String VERSION = "1.0.0";
    private static final String LICENSE_PREFIX = "MOCK-";
    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private final Random random;
    private volatile boolean initialized;
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> task;
    private ScanListener listener;

    public MockScannerSdk() {
        this(new Random());
    }

    public MockScannerSdk(Random random) {
        this.random = random;
    }

    public String getVersion() {
        return VERSION;
    }

    /**
     * この SDK が jar と aar のどちらでビルドされたか（"jar" / "aar"、不明なら "unknown"）。
     * META-INF/mock-scanner-sdk.properties から読む。差し替えが効いているかを確かめるための目印。
     */
    public String getPackaging() {
        try (InputStream in = MockScannerSdk.class.getResourceAsStream("/META-INF/mock-scanner-sdk.properties")) {
            if (in == null) {
                return "unknown";
            }
            Properties props = new Properties();
            props.load(in);
            return props.getProperty("packaging", "unknown");
        } catch (IOException e) {
            return "unknown";
        }
    }

    public void initialize(String licenseKey) throws ScannerException {
        if (licenseKey == null || licenseKey.isBlank() || !licenseKey.startsWith(LICENSE_PREFIX)) {
            log("initialize failed: invalid license key");
            throw new ScannerException("E_LICENSE_INVALID", "ライセンスキーが不正です");
        }
        initialized = true;
        log("initialized (version " + VERSION + ", packaging " + getPackaging() + ")");
    }

    public boolean isInitialized() {
        return initialized;
    }

    public synchronized void startScan(ScanConfig config, ScanListener listener) throws ScannerException {
        if (!initialized) {
            throw new ScannerException("E_NOT_INITIALIZED", "SDK が初期化されていません");
        }
        if (isScanning()) {
            throw new ScannerException("E_ALREADY_SCANNING", "すでに読み取り中です");
        }
        this.listener = listener;
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "MockScannerSdk-scan");
            t.setDaemon(true);
            return t;
        });
        log("startScan intervalMs=" + config.getIntervalMs() + " errorRate=" + config.getErrorRate());
        listener.onStateChanged(ScannerState.SCANNING);
        task = executor.scheduleAtFixedRate(
            () -> tick(config, listener),
            config.getIntervalMs(),
            config.getIntervalMs(),
            TimeUnit.MILLISECONDS
        );
    }

    public synchronized void stopScan() {
        if (!isScanning()) {
            return;
        }
        task.cancel(false);
        executor.shutdownNow();
        task = null;
        executor = null;
        log("stopScan");
        ScanListener l = listener;
        listener = null;
        l.onStateChanged(ScannerState.STOPPED);
    }

    public synchronized boolean isScanning() {
        return task != null;
    }

    private void tick(ScanConfig config, ScanListener l) {
        // 確認と通知を同じロックの中で行う。stopScan も同じロックで STOPPED を通知するので、
        // 「STOPPED の後に結果が届く」ことがない（ロックを外してから通知すると、その隙に止められてしまう）。
        synchronized (this) {
            if (listener != l) {
                return;
            }
            if (random.nextDouble() < config.getErrorRate()) {
                log("error E_SENSOR_TIMEOUT");
                l.onError(new ScanError("E_SENSOR_TIMEOUT", "一時的に読み取れませんでした"));
                return;
            }
            ScanResult result = nextResult();
            log("scanned " + result);
            l.onScanned(result);
        }
    }

    private ScanResult nextResult() {
        BarcodeFormat[] formats = BarcodeFormat.values();
        BarcodeFormat format = formats[random.nextInt(formats.length)];
        String value = switch (format) {
            case QR_CODE -> randomChars(ALNUM, 8);
            case EAN_13 -> randomChars("0123456789", 13);
            case CODE_128 -> "LAB-" + randomChars("0123456789", 6);
        };
        return new ScanResult(value, format, System.currentTimeMillis());
    }

    private String randomChars(String alphabet, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    private static void log(String message) {
        System.out.println("[MockScannerSdk] " + message);
    }
}
