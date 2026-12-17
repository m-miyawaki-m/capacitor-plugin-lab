package com.vendor.devicesdk;

import android.content.Context;

/**
 * 【空実装】付属機器用 SDK（device-sdk.aar）の代わり。
 *
 * <p>android/app/libs/device-sdk.aar が無いときだけビルドに入る（android/app/build.gradle の sdkAars）。
 * .aar を置くとこのファイルは使われなくなる。
 *
 * <p>目的は「SDK が無くてもビルドが通り、画面からネイティブまでの道筋を確かめられる」ことだけ。
 * Bluetooth は使わない。探すと決まった機器が 1 台見つかり、つなぐと必ずつながり、
 * 読み取りを始めると決まった値（{@code STUB-DEVICE-0001}）を 1 回だけ返す。
 *
 * <p>本物の SDK とパッケージ名・クラス名・メソッドをそろえておく必要がある（DeviceSdkAdapter がこの形で呼ぶため）。
 * 本物の API に合わせて DeviceSdkAdapter を書き換えたら、このファイルも同じ形に直す（使うメソッドだけでよい）。
 */
public class DeviceSdk {

    /** 切断の理由: アプリが切った。 */
    public static final int REASON_USER = 0;
    /** 切断の理由: 電波が切れた。 */
    public static final int REASON_LINK_LOST = 1;

    /** エラー番号: ライセンスキーが不正。 */
    public static final int ERROR_LICENSE = 1;
    /** エラー番号: 初期化していない。 */
    public static final int ERROR_NOT_INITIALIZED = 2;
    /** エラー番号: 機器が見つからない。 */
    public static final int ERROR_NOT_FOUND = 3;
    /** エラー番号: つながっていない。 */
    public static final int ERROR_NOT_CONNECTED = 4;
    /** エラー番号: 処理中（読み取り中・接続中）。 */
    public static final int ERROR_BUSY = 5;
    /** エラー番号: 一時的に読み取れなかった。 */
    public static final int ERROR_READ = 10;

    /** 空実装で見つかる機器のアドレス。 */
    private static final String STUB_ADDRESS = "00:00:00:00:00:01";

    private boolean initialized;
    private String connectedAddress;
    private ConnectionCallback connectionCallback;
    private volatile boolean triggering;

    /** @param context アプリの Context（空実装では使わない） */
    public DeviceSdk(Context context) {}

    /** @return SDK のバージョン */
    public String getVersion() {
        return "0.0.0-stub";
    }

    /**
     * 初期化する。空実装では、キーが空でなければ成功する。
     *
     * @param licenseKey ライセンスキー
     * @throws DeviceSdkException キーが空のとき {@link #ERROR_LICENSE}
     */
    public synchronized void init(String licenseKey) throws DeviceSdkException {
        if (licenseKey == null || licenseKey.isEmpty()) {
            throw new DeviceSdkException(ERROR_LICENSE, "license key is empty");
        }
        initialized = true;
    }

    /**
     * 周りの機器を探す。空実装では、0.3 秒後に 1 台見つかって終わる。
     *
     * @param callback 見つかった機器を受け取る先
     * @throws DeviceSdkException {@link #ERROR_NOT_INITIALIZED}
     */
    public synchronized void discover(DiscoveryCallback callback) throws DeviceSdkException {
        requireInitialized();
        new Thread(() -> {
            sleep(300);
            callback.onFound(new Peripheral(STUB_ADDRESS, "Stub Device", -50));
            callback.onFinished();
        }, "device-sdk-stub").start();
    }

    /**
     * 機器につなぐ。空実装では、知っているアドレスなら 0.3 秒後に必ずつながる。
     *
     * @param address  機器のアドレス
     * @param callback 接続の変化を受け取る先
     * @throws DeviceSdkException {@link #ERROR_NOT_INITIALIZED} / {@link #ERROR_NOT_FOUND} / {@link #ERROR_BUSY}
     */
    public synchronized void connect(String address, ConnectionCallback callback) throws DeviceSdkException {
        requireInitialized();
        if (connectedAddress != null) {
            throw new DeviceSdkException(ERROR_BUSY, "already connected");
        }
        if (!STUB_ADDRESS.equals(address)) {
            throw new DeviceSdkException(ERROR_NOT_FOUND, "device not found: " + address);
        }
        connectedAddress = address;
        connectionCallback = callback;
        new Thread(() -> {
            sleep(300);
            callback.onConnected(address);
        }, "device-sdk-stub").start();
    }

    /** 機器との接続を切る。つながっていなければ何もしない。 */
    public void disconnect() {
        String address;
        ConnectionCallback callback;
        synchronized (this) {
            if (connectedAddress == null) {
                return;
            }
            triggering = false;
            address = connectedAddress;
            callback = connectionCallback;
            connectedAddress = null;
            connectionCallback = null;
        }
        callback.onDisconnected(address, REASON_USER);
    }

    /**
     * 読み取り（トリガー）を始める。空実装では、0.5 秒後に決まった値を 1 回だけ返す。
     *
     * @param callback 読み取った値を受け取る先
     * @throws DeviceSdkException {@link #ERROR_NOT_CONNECTED} / {@link #ERROR_BUSY}
     */
    public synchronized void startTrigger(DataCallback callback) throws DeviceSdkException {
        if (connectedAddress == null) {
            throw new DeviceSdkException(ERROR_NOT_CONNECTED, "not connected");
        }
        if (triggering) {
            throw new DeviceSdkException(ERROR_BUSY, "already triggering");
        }
        triggering = true;
        new Thread(() -> {
            sleep(500);
            if (triggering) {
                callback.onData(new Payload("STUB-DEVICE-0001", "QR", System.currentTimeMillis()));
            }
        }, "device-sdk-stub").start();
    }

    /** 読み取りを止める。止まっていれば何もしない。 */
    public synchronized void stopTrigger() {
        triggering = false;
    }

    /** @return 読み取り中なら {@code true} */
    public boolean isTriggering() {
        return triggering;
    }

    private void requireInitialized() throws DeviceSdkException {
        if (!initialized) {
            throw new DeviceSdkException(ERROR_NOT_INITIALIZED, "not initialized");
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 機器を探した結果を受け取る口。 */
    public interface DiscoveryCallback {
        /** @param peripheral 見つかった機器 */
        void onFound(Peripheral peripheral);

        /** 探し終わった。 */
        void onFinished();
    }

    /** 接続の変化を受け取る口。 */
    public interface ConnectionCallback {
        /** @param address つながった機器 */
        void onConnected(String address);

        /**
         * @param address 切れた機器
         * @param reason  理由（{@code REASON_*}）
         */
        void onDisconnected(String address, int reason);
    }

    /** 読み取った値を受け取る口。 */
    public interface DataCallback {
        /** @param payload 読み取った値 */
        void onData(Payload payload);

        /**
         * @param errorCode エラー番号（{@code ERROR_*}）
         * @param message   メッセージ
         */
        void onDataError(int errorCode, String message);
    }

    /** 見つかった機器。 */
    public static final class Peripheral {
        private final String address;
        private final String name;
        private final int rssi;

        /**
         * @param address アドレス
         * @param name    名前
         * @param rssi    電波の強さ（dBm）
         */
        public Peripheral(String address, String name, int rssi) {
            this.address = address;
            this.name = name;
            this.rssi = rssi;
        }

        /** @return アドレス */
        public String getAddress() {
            return address;
        }

        /** @return 名前 */
        public String getName() {
            return name;
        }

        /** @return 電波の強さ（dBm） */
        public int getRssi() {
            return rssi;
        }
    }

    /** 1 回分の読み取り結果。 */
    public static final class Payload {
        private final String barcode;
        private final String codeType;
        private final long receivedAt;

        /**
         * @param barcode    値
         * @param codeType   形式の名前（{@code "QR"}、{@code "EAN13"}、{@code "CODE128"}、{@code "DATAMATRIX"}）
         * @param receivedAt 受け取った時刻（エポックミリ秒）
         */
        public Payload(String barcode, String codeType, long receivedAt) {
            this.barcode = barcode;
            this.codeType = codeType;
            this.receivedAt = receivedAt;
        }

        /** @return 値 */
        public String getBarcode() {
            return barcode;
        }

        /** @return 形式の名前 */
        public String getCodeType() {
            return codeType;
        }

        /** @return 受け取った時刻（エポックミリ秒） */
        public long getReceivedAt() {
            return receivedAt;
        }
    }

    /** SDK の例外。 */
    public static class DeviceSdkException extends Exception {
        private final int errorCode;

        /**
         * @param errorCode エラー番号
         * @param message   メッセージ
         */
        public DeviceSdkException(int errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        /** @return エラー番号 */
        public int getErrorCode() {
            return errorCode;
        }
    }
}
