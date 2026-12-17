package com.vendor.camerasdk;

import android.content.Context;

/**
 * 【空実装】カメラ用 SDK（camera-sdk.aar）の代わり。
 *
 * <p>android/app/libs/camera-sdk.aar が無いときだけビルドに入る（android/app/build.gradle の sdkAars）。
 * .aar を置くとこのファイルは使われなくなる。
 *
 * <p>目的は「SDK が無くてもビルドが通り、画面からネイティブまでの道筋を確かめられる」ことだけ。
 * 読み取りを始めると、決まった値（{@code STUB-CAMERA-0001}）を 1 回だけ返す。カメラは使わない。
 *
 * <p>本物の SDK とパッケージ名・クラス名・メソッドをそろえておく必要がある（CameraSdkAdapter がこの形で呼ぶため）。
 * 本物の API に合わせて CameraSdkAdapter を書き換えたら、このファイルも同じ形に直す（使うメソッドだけでよい）。
 */
public class CameraSdk {

    /** 形式の番号: QR コード。 */
    public static final int SYMBOLOGY_QR = 1;
    /** 形式の番号: EAN-13。 */
    public static final int SYMBOLOGY_EAN13 = 2;
    /** 形式の番号: Code 128。 */
    public static final int SYMBOLOGY_CODE128 = 3;

    /** エラー番号: ライセンスキーが不正。 */
    public static final int ERROR_LICENSE = 100;
    /** エラー番号: 初期化していない。 */
    public static final int ERROR_NOT_INITIALIZED = 101;
    /** エラー番号: すでに読み取り中。 */
    public static final int ERROR_BUSY = 102;
    /** エラー番号: 一時的に読み取れなかった。 */
    public static final int ERROR_TIMEOUT = 200;

    private boolean initialized;
    private volatile boolean scanning;

    /** @param context アプリの Context（空実装では使わない） */
    public CameraSdk(Context context) {}

    /** @return SDK のバージョン */
    public String getVersion() {
        return "0.0.0-stub";
    }

    /**
     * 初期化する。空実装では、キーが空でなければ成功する。
     *
     * @param licenseKey ライセンスキー
     * @throws CameraSdkException キーが空のとき {@link #ERROR_LICENSE}
     */
    public synchronized void init(String licenseKey) throws CameraSdkException {
        if (licenseKey == null || licenseKey.isEmpty()) {
            throw new CameraSdkException(ERROR_LICENSE, "license key is empty");
        }
        initialized = true;
    }

    /**
     * 読み取りを始める。空実装では、0.5 秒後に決まった値を 1 回だけ返す。
     *
     * @param callback 結果を受け取る先
     * @throws CameraSdkException {@link #ERROR_NOT_INITIALIZED} / {@link #ERROR_BUSY}
     */
    public synchronized void startScan(ScanCallback callback) throws CameraSdkException {
        if (!initialized) {
            throw new CameraSdkException(ERROR_NOT_INITIALIZED, "not initialized");
        }
        if (scanning) {
            throw new CameraSdkException(ERROR_BUSY, "already scanning");
        }
        scanning = true;
        new Thread(() -> {
            sleep(500);
            if (scanning) {
                callback.onScanned(new ScanData("STUB-CAMERA-0001", SYMBOLOGY_QR, System.currentTimeMillis()));
            }
        }, "camera-sdk-stub").start();
    }

    /** 読み取りを止める。止まっていれば何もしない。 */
    public synchronized void stopScan() {
        scanning = false;
    }

    /** @return 読み取り中なら {@code true} */
    public boolean isScanning() {
        return scanning;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 読み取りの結果を受け取る口。 */
    public interface ScanCallback {
        /** @param data 読み取れた値 */
        void onScanned(ScanData data);

        /**
         * @param errorCode エラー番号（{@code ERROR_*}）
         * @param message   メッセージ
         */
        void onScanError(int errorCode, String message);
    }

    /** 1 回分の読み取り結果。 */
    public static final class ScanData {
        private final String text;
        private final int symbology;
        private final long timestampMillis;

        /**
         * @param text            値
         * @param symbology       形式の番号（{@code SYMBOLOGY_*}）
         * @param timestampMillis 読み取った時刻（エポックミリ秒）
         */
        public ScanData(String text, int symbology, long timestampMillis) {
            this.text = text;
            this.symbology = symbology;
            this.timestampMillis = timestampMillis;
        }

        /** @return 値 */
        public String getText() {
            return text;
        }

        /** @return 形式の番号 */
        public int getSymbology() {
            return symbology;
        }

        /** @return 読み取った時刻（エポックミリ秒） */
        public long getTimestampMillis() {
            return timestampMillis;
        }
    }

    /** SDK の例外。 */
    public static class CameraSdkException extends Exception {
        private final int errorCode;

        /**
         * @param errorCode エラー番号
         * @param message   メッセージ
         */
        public CameraSdkException(int errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        /** @return エラー番号 */
        public int getErrorCode() {
            return errorCode;
        }
    }
}
