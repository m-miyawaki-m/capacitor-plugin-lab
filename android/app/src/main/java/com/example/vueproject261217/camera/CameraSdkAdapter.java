package com.example.vueproject261217.camera;

import android.content.Context;
import com.example.vueproject261217.externalreader.ReadStateChange;
import com.example.vueproject261217.externalreader.ReaderAdapter;
import com.example.vueproject261217.externalreader.ReaderException;
import com.example.vueproject261217.externalreader.ReaderListener;
import com.example.vueproject261217.externalreader.ReaderSource;
import com.vendor.camerasdk.CameraSdk;

/**
 * カメラ用 SDK を包むアダプター。
 *
 * <pre>
 *   ExternalReaderPlugin ──(ReaderAdapter の形)──▶ CameraSdkAdapter ──(SDK の形)──▶ CameraSdk
 *                                                      │
 *                                                      └ 結果・エラーは CameraSdkMapper で直して ReaderListener へ
 * </pre>
 *
 * <h2>SDK とプラグインの言葉の対応</h2>
 * <table>
 *   <caption>カメラ用 SDK → プラグイン</caption>
 *   <tr><th>SDK</th><th>プラグイン</th></tr>
 *   <tr><td>{@code init(key)}</td><td>{@link #initialize(String)}</td></tr>
 *   <tr><td>{@code startScan(callback)} / {@code stopScan()}</td><td>{@link #startRead()} / {@link #stopRead()}</td></tr>
 *   <tr><td>{@code ScanCallback.onScanned(ScanData)}</td><td>{@code listener.onReadResult(ReadResult)}</td></tr>
 *   <tr><td>{@code ScanCallback.onScanError(code, message)}</td><td>{@code listener.onReadError(ReadError)}</td></tr>
 *   <tr><td>{@code CameraSdkException(errorCode)}</td><td>{@link ReaderException}（{@link CameraSdkMapper#toReaderException}）</td></tr>
 * </table>
 *
 * <h2>実物の SDK に差し替えるとき</h2>
 * SDK のメソッド名・コールバックの形に合わせて、このクラスと {@link CameraSdkMapper} を書き換える。
 * {@code ReaderAdapter} の形（public のメソッド）は変えない。変えなければ、プラグインと JS は触らずに済む。
 *
 * <h2>スレッド</h2>
 * 公開メソッドは synchronized。SDK のコールバックは SDK 内部のスレッドから届き、そのまま listener に渡す。
 */
public final class CameraSdkAdapter implements ReaderAdapter {

    private final CameraSdk sdk;
    private final ReaderListener listener;
    /** 読み取り中か（状態の通知を 1 回ずつにするため、アダプター自身でも持つ）。 */
    private boolean reading;

    /**
     * 本番用。SDK をここで作る。
     *
     * @param context  アプリの Context（SDK に渡す）
     * @param listener 結果・状態を知らせる先（{@code ExternalReaderPlugin}）
     */
    public CameraSdkAdapter(Context context, ReaderListener listener) {
        this(new CameraSdk(context), listener);
    }

    /**
     * SDK を外から渡す（テストで偽物の SDK を使うため）。
     *
     * @param sdk      包む SDK
     * @param listener 結果・状態を知らせる先
     */
    CameraSdkAdapter(CameraSdk sdk, ReaderListener listener) {
        this.sdk = sdk;
        this.listener = listener;
    }

    @Override
    public String source() {
        return ReaderSource.CAMERA;
    }

    @Override
    public String sdkVersion() {
        return sdk.getVersion();
    }

    @Override
    public synchronized void initialize(String licenseKey) throws ReaderException {
        try {
            sdk.init(licenseKey);
        } catch (CameraSdk.CameraSdkException e) {
            throw CameraSdkMapper.toReaderException(e);
        }
    }

    @Override
    public synchronized void startRead() throws ReaderException {
        if (reading) {
            throw new ReaderException(ReaderException.ALREADY_READING, "カメラはすでに読み取り中です");
        }
        try {
            sdk.startScan(
                new CameraSdk.ScanCallback() {
                    @Override
                    public void onScanned(CameraSdk.ScanData data) {
                        listener.onReadResult(CameraSdkMapper.toReadResult(data));
                    }

                    @Override
                    public void onScanError(int errorCode, String message) {
                        listener.onReadError(CameraSdkMapper.toReadError(errorCode, message));
                    }
                }
            );
        } catch (CameraSdk.CameraSdkException e) {
            throw CameraSdkMapper.toReaderException(e);
        }
        reading = true;
        listener.onReadStateChange(new ReadStateChange(ReaderSource.CAMERA, ReadStateChange.READING));
    }

    @Override
    public synchronized void stopRead() {
        if (!reading) {
            return;
        }
        sdk.stopScan();
        reading = false;
        listener.onReadStateChange(new ReadStateChange(ReaderSource.CAMERA, ReadStateChange.STOPPED));
    }

    @Override
    public synchronized boolean isReading() {
        return reading;
    }

    /** カメラには切断がないので、止めるだけ。 */
    @Override
    public void close() {
        stopRead();
    }
}
