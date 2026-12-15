package com.example.mockble.sdk;

import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 外部接続（BLE）カメラの SDK の代役。
 * 本物の BLE 通信はせず、「探す → 接続 → 読み取り → 切断（または電波切れ）」を時間差と乱数で再現する。
 *
 * 呼ぶ順番: initialize → startDiscovery（任意）→ connect → startTrigger → stopTrigger → disconnect
 *
 * コールバックは SDK のロックを持ったまま、SDK 内部のスレッドから呼ぶ。
 * コールバックの中から別スレッドで SDK を呼んで待ち合わせないこと。
 */
public final class MockBleCameraSdk {

    public static final String VERSION = "2.0.0";
    private static final String LICENSE_PREFIX = "BLE-";
    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    /** 周りにある（ことにする）カメラ。 */
    static final List<BleDevice> NEARBY = List.of(
        new BleDevice("AA:BB:CC:00:00:01", "Mock BLE Camera 01", -48),
        new BleDevice("AA:BB:CC:00:00:02", "Mock BLE Camera 02", -63),
        new BleDevice("AA:BB:CC:00:00:03", "Mock BLE Camera 03", -77)
    );

    private final Random random;
    private final long stepMs;
    private final ScheduledExecutorService executor;

    private volatile boolean initialized;

    // 探す
    private ScheduledFuture<?> discoveryTask;
    private DiscoveryListener discoveryListener;

    // 接続
    private LinkState linkState = LinkState.DISCONNECTED;
    private String linkedAddress;
    private LinkListener linkListener;
    private ScheduledFuture<?> connectTask;

    // 読み取り
    private ScheduledFuture<?> triggerTask;
    private TriggerListener triggerListener;

    public MockBleCameraSdk() {
        this(new Random(), 300);
    }

    /**
     * @param stepMs 「見つかる」「つながる」までの時間の単位（テストでは短くする）
     */
    public MockBleCameraSdk(Random random, long stepMs) {
        this.random = random;
        this.stepMs = stepMs;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "MockBleCameraSdk");
            t.setDaemon(true);
            return t;
        });
    }

    public String getVersion() {
        return VERSION;
    }

    public void initialize(String licenseKey) throws BleCameraException {
        if (licenseKey == null || licenseKey.isBlank() || !licenseKey.startsWith(LICENSE_PREFIX)) {
            log("initialize failed: invalid license key");
            throw new BleCameraException("LICENSE_INVALID", "ライセンスキーが不正です");
        }
        initialized = true;
        log("initialized (version " + VERSION + ")");
    }

    public boolean isInitialized() {
        return initialized;
    }

    // ---- 探す -------------------------------------------------------------

    /** 周りのカメラを探す。stepMs ごとに 1 台ずつ見つかり、全部見つかると onDiscoveryFinished が呼ばれる。 */
    public synchronized void startDiscovery(DiscoveryListener listener) throws BleCameraException {
        requireInitialized();
        stopDiscovery();
        discoveryListener = listener;
        final DiscoveryListener l = listener;
        final int[] index = { 0 };
        log("startDiscovery");
        discoveryTask = executor.scheduleAtFixedRate(
            () -> {
                synchronized (this) {
                    if (discoveryListener != l) {
                        return;
                    }
                    if (index[0] < NEARBY.size()) {
                        l.onDeviceFound(NEARBY.get(index[0]++));
                    } else {
                        finishDiscovery();
                    }
                }
            },
            stepMs,
            stepMs,
            TimeUnit.MILLISECONDS
        );
    }

    public synchronized void stopDiscovery() {
        if (discoveryTask == null) {
            return;
        }
        finishDiscovery();
    }

    public synchronized boolean isDiscovering() {
        return discoveryTask != null;
    }

    private void finishDiscovery() {
        discoveryTask.cancel(false);
        discoveryTask = null;
        DiscoveryListener l = discoveryListener;
        discoveryListener = null;
        log("discovery finished");
        l.onDiscoveryFinished();
    }

    // ---- 接続 -------------------------------------------------------------

    /** 接続を始める。stepMs 後に CONNECTED になる（呼んだ直後に CONNECTING が届く）。 */
    public synchronized void connect(String address, LinkListener listener) throws BleCameraException {
        requireInitialized();
        if (linkState != LinkState.DISCONNECTED) {
            throw new BleCameraException("ALREADY_CONNECTED", "すでに接続しています: " + linkedAddress);
        }
        if (NEARBY.stream().noneMatch(d -> d.getAddress().equals(address))) {
            throw new BleCameraException("DEVICE_NOT_FOUND", "カメラが見つかりません: " + address);
        }
        linkListener = listener;
        linkedAddress = address;
        setLinkState(LinkState.CONNECTING);
        log("connect " + address);
        final LinkListener l = listener;
        connectTask = executor.schedule(
            () -> {
                synchronized (this) {
                    if (linkListener != l || linkState != LinkState.CONNECTING) {
                        return;
                    }
                    connectTask = null;
                    setLinkState(LinkState.CONNECTED);
                }
            },
            stepMs,
            TimeUnit.MILLISECONDS
        );
    }

    /** 切断する。読み取り中なら先に止める。つながっていなければ何もしない。 */
    public synchronized void disconnect() {
        if (linkState == LinkState.DISCONNECTED) {
            return;
        }
        dropLink(DisconnectReason.REQUESTED);
    }

    public synchronized LinkState getLinkState() {
        return linkState;
    }

    /** つながっている（またはつなぎに行っている）カメラのアドレス。なければ null。 */
    public synchronized String getLinkedAddress() {
        return linkedAddress;
    }

    private void setLinkState(LinkState state) {
        linkState = state;
        linkListener.onLinkStateChanged(linkedAddress, state);
    }

    private void dropLink(DisconnectReason reason) {
        endTrigger();
        if (connectTask != null) {
            connectTask.cancel(false);
            connectTask = null;
        }
        String address = linkedAddress;
        LinkListener l = linkListener;
        setLinkState(LinkState.DISCONNECTED);
        linkedAddress = null;
        linkListener = null;
        log("disconnected " + address + " (" + reason + ")");
        l.onDisconnected(address, reason);
    }

    // ---- 読み取り ----------------------------------------------------------

    public synchronized void startTrigger(TriggerSettings settings, TriggerListener listener) throws BleCameraException {
        requireInitialized();
        if (linkState != LinkState.CONNECTED) {
            throw new BleCameraException("NOT_CONNECTED", "カメラにつながっていません");
        }
        if (triggerTask != null) {
            throw new BleCameraException("BUSY", "すでに読み取り中です");
        }
        triggerListener = listener;
        final TriggerListener l = listener;
        log("startTrigger intervalMs=" + settings.getIntervalMs());
        l.onTriggerActive(true);
        triggerTask = executor.scheduleAtFixedRate(
            () -> tick(settings, l),
            settings.getIntervalMs(),
            settings.getIntervalMs(),
            TimeUnit.MILLISECONDS
        );
    }

    public synchronized void stopTrigger() {
        endTrigger();
    }

    public synchronized boolean isTriggerActive() {
        return triggerTask != null;
    }

    private void endTrigger() {
        if (triggerTask == null) {
            return;
        }
        triggerTask.cancel(false);
        triggerTask = null;
        TriggerListener l = triggerListener;
        triggerListener = null;
        log("stopTrigger");
        l.onTriggerActive(false);
    }

    private void tick(TriggerSettings settings, TriggerListener l) {
        // 端末カメラの SDK と同じく、確認と通知を同じロックの中で行う（止めた後に結果が届かないように）。
        synchronized (this) {
            if (triggerListener != l) {
                return;
            }
            double r = random.nextDouble();
            if (r < settings.getLinkLossRate()) {
                dropLink(DisconnectReason.LINK_LOST);
                return;
            }
            if (random.nextDouble() < settings.getFailureRate()) {
                l.onDecodeFailed("DECODE_TIMEOUT");
                return;
            }
            DecodedData data = nextData();
            log("decoded " + data);
            l.onDecoded(data);
        }
    }

    private DecodedData nextData() {
        Symbology[] all = Symbology.values();
        Symbology s = all[random.nextInt(all.length)];
        String text = switch (s) {
            case QR -> "EXT-" + randomChars(ALNUM, 8);
            case EAN13 -> randomChars("0123456789", 13);
            case CODE128 -> "BLE-" + randomChars("0123456789", 6);
            case DATA_MATRIX -> "DM" + randomChars(ALNUM, 10);
        };
        return new DecodedData(text, s, linkedAddress, System.currentTimeMillis());
    }

    private void requireInitialized() throws BleCameraException {
        if (!initialized) {
            throw new BleCameraException("NOT_INITIALIZED", "SDK が初期化されていません");
        }
    }

    private String randomChars(String alphabet, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    private static void log(String message) {
        System.out.println("[MockBleCameraSdk] " + message);
    }
}
