package com.example.mockscanner.plugin;

import com.example.mockble.sdk.BleCameraException;
import com.example.mockble.sdk.BleDevice;
import com.example.mockble.sdk.DecodedData;
import com.example.mockble.sdk.DisconnectReason;
import com.example.mockble.sdk.DiscoveryListener;
import com.example.mockble.sdk.LinkListener;
import com.example.mockble.sdk.LinkState;
import com.example.mockble.sdk.MockBleCameraSdk;
import com.example.mockble.sdk.TriggerListener;
import com.example.mockble.sdk.TriggerSettings;

/**
 * adapter2: 外部接続（BLE）カメラの SDK を包むアダプター。
 *
 * <h2>役割</h2>
 * 外部カメラの SDK の呼び方を知っている唯一のクラス。端末カメラ（adapter1）と比べて仕事が 2 つ多い。
 * <ol>
 *   <li><b>読み取り</b>: {@link ScannerSourceAdapter}（共通の形）に合わせる。端末カメラと同じ形の結果・状態を送る。</li>
 *   <li><b>探す</b>: 周りのカメラを探し、見つかったものを {@link DeviceDto} にして知らせる。</li>
 *   <li><b>接続</b>: つなぐ・切る。接続状態の変化（電波切れを含む）を知らせる。</li>
 * </ol>
 * 2 と 3 は端末カメラにはない操作なので、共通の形には入れず、このクラスだけの public メソッドにしている
 * （プラグイン本体はこのクラスを直接呼ぶ）。
 *
 * <h2>状態は 2 つある（混ぜないこと）</h2>
 * <pre>
 *   接続の状態（このクラスだけ）: disconnected → connecting → connected → disconnected
 *   読み取りの状態（共通）      :                         idle → scanning → stopped
 * </pre>
 * 読み取りは「接続している間」にしかできない。読み取り中に電波が切れたときは、SDK が
 * ① 読み取りを止める（stopped）→ ② 切断する（disconnected, linkLost）の順で知らせてくるので、そのまま JS に流す。
 *
 * <h2>SDK とプラグインの言葉の対応（ここと BleResultMapper で翻訳している）</h2>
 * <table>
 *   <caption>外部カメラの SDK → プラグイン</caption>
 *   <tr><th>SDK</th><th>プラグイン（JS に出す形）</th></tr>
 *   <tr><td>{@code BleCameraException(reason)}（例: NOT_CONNECTED）</td><td>{@link SourceAdapterException}（例: E_NOT_CONNECTED）</td></tr>
 *   <tr><td>{@code TriggerListener.onDecoded(DecodedData)}</td><td>{@code events.onResult(ScanResultDto)}（deviceId 付き）</td></tr>
 *   <tr><td>{@code TriggerListener.onDecodeFailed("DECODE_TIMEOUT")}</td><td>{@code events.onError("external", "E_SENSOR_TIMEOUT", …)}（端末カメラと同じコード）</td></tr>
 *   <tr><td>{@code TriggerListener.onTriggerActive(true / false)}</td><td>{@code events.onStateChange("external", "scanning" / "stopped")}</td></tr>
 *   <tr><td>{@code LinkListener.onLinkStateChanged(CONNECTING / CONNECTED)}</td><td>{@code events.onConnectionStateChange("connecting" / "connected", …)}</td></tr>
 *   <tr><td>{@code LinkListener.onDisconnected(REQUESTED / LINK_LOST)}</td><td>{@code events.onConnectionStateChange("disconnected", …, "requested" / "linkLost")}</td></tr>
 * </table>
 *
 * <h2>実物の SDK に差し替えるとき</h2>
 * <ul>
 *   <li>書き換えるのは、このクラスと {@link BleResultMapper}（と build.gradle の依存）。</li>
 *   <li>実物の BLE SDK はたいてい Context を必要とする。コンストラクタで受け取り、プラグイン本体の load() で渡す。</li>
 *   <li>実物の SDK が「探す」を時間で自動終了しない場合は、このクラスでタイマーを持って stopDiscovery する
 *       （探しっぱなしは電池を使い、Android の BLE スキャンの回数制限にもかかりやすい）。</li>
 *   <li>Wi‑Fi のカメラを足すときは、このクラスを直さず、同じ形の別のアダプター（例: WifiScannerAdapter）を作る。
 *       メーカーの SDK が 1 つで BLE と Wi‑Fi の両方を扱うなら、connect の引数で接続方式を選ぶ形でもよい。</li>
 * </ul>
 */
public final class BleScannerAdapter implements ScannerSourceAdapter {

    /** 包んでいる SDK。外から差し込む（テストでは「見つかる・つながる」までの時間を短くした SDK を渡す）。 */
    private final MockBleCameraSdk sdk;
    /** 結果・状態・接続を知らせる先。 */
    private final ScannerEvents events;

    public BleScannerAdapter(MockBleCameraSdk sdk, ScannerEvents events) {
        this.sdk = sdk;
        this.events = events;
    }

    @Override
    public String source() {
        return ScannerSource.EXTERNAL;
    }

    @Override
    public String getVersion() {
        return sdk.getVersion();
    }

    /** SDK を初期化する。外部カメラの SDK のキーは {@code BLE-} で始まる（端末カメラとは別のキー）。 */
    @Override
    public void initialize(String licenseKey) throws SourceAdapterException {
        try {
            sdk.initialize(licenseKey);
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    // =====================================================================
    // 探す・接続（外部カメラだけ。共通の形には入れない）
    // =====================================================================

    /**
     * 周りのカメラを探し始める。見つかるたびに onDeviceFound、探し終わると onDiscoveryFinished が届く。
     * 探している途中に呼ぶと、SDK が最初から探し直す。
     *
     * @throws SourceAdapterException E_NOT_INITIALIZED
     */
    public void startDiscovery() throws SourceAdapterException {
        try {
            sdk.startDiscovery(
                new DiscoveryListener() {
                    /** SDK のカメラの型（BleDevice）を、JS に出す形（DeviceDto）に直して知らせる */
                    @Override
                    public void onDeviceFound(BleDevice device) {
                        events.onDeviceFound(BleResultMapper.toDto(device));
                    }

                    @Override
                    public void onDiscoveryFinished() {
                        events.onDiscoveryFinished();
                    }
                }
            );
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    /** 探すのをやめる。探していなければ何もしない。 */
    public void stopDiscovery() {
        sdk.stopDiscovery();
    }

    /**
     * 接続を始める。このメソッドは「つなぎに行き始めた」ところで戻る。
     * つながったかどうかは onConnectionStateChange（connecting → connected）で届く。
     *
     * <p>deviceId は startDiscovery で届いた DeviceDto の deviceId（BLE のアドレス）。
     *
     * @throws SourceAdapterException E_INVALID_ARGUMENT（空）/ E_NOT_INITIALIZED / E_DEVICE_NOT_FOUND /
     *     E_ALREADY_CONNECTED（すでにつながっている・つなぎに行っている）
     */
    public void connect(String deviceId) throws SourceAdapterException {
        // SDK に渡す前に、空の値はこちらで弾く（SDK によっては null で落ちるため）
        if (deviceId == null || deviceId.isBlank()) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", "deviceId を指定してください");
        }
        try {
            sdk.connect(
                deviceId,
                new LinkListener() {
                    /**
                     * 接続状態の変化。CONNECTING と CONNECTED はここで送る。
                     * DISCONNECTED はここでは送らない（理由が分からないため）。直後の onDisconnected で理由と一緒に送る。
                     */
                    @Override
                    public void onLinkStateChanged(String address, LinkState state) {
                        if (state != LinkState.DISCONNECTED) {
                            events.onConnectionStateChange(BleResultMapper.toConnectionStateName(state), address, null);
                        }
                    }

                    /** 切断。自分で切った（requested）のか、電波が切れた（linkLost）のかを付けて送る */
                    @Override
                    public void onDisconnected(String address, DisconnectReason reason) {
                        events.onConnectionStateChange("disconnected", address, BleResultMapper.toReasonName(reason));
                    }
                }
            );
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    /** 切断する。読み取り中なら SDK が先に止める（stopped → disconnected の順で届く）。つながっていなければ何もしない。 */
    public void disconnect() {
        sdk.disconnect();
    }

    /** つながっている（connected）か。つなぎに行っている途中（connecting）は false。 */
    public boolean isConnected() {
        return sdk.getLinkState() == LinkState.CONNECTED;
    }

    /** つながっている（またはつなぎに行っている）カメラの deviceId。なければ null。 */
    public String getConnectedDeviceId() {
        return sdk.getLinkedAddress();
    }

    /** 今の接続状態を JS 用の名前（disconnected / connecting / connected）で返す。 */
    public String getConnectionState() {
        return BleResultMapper.toConnectionStateName(sdk.getLinkState());
    }

    // =====================================================================
    // 読み取り（共通の形）
    // =====================================================================

    /**
     * 読み取りを始める。接続していなければ E_NOT_CONNECTED。
     *
     * <ol>
     *   <li>プラグインのオプションを SDK の設定（{@code TriggerSettings}）に変える。
     *       errorRate は SDK では failureRate という名前。linkLossRate はダミー専用（実物の SDK にはない）。</li>
     *   <li>SDK にリスナーを渡して開始する。結果には、どのカメラで読んだか（deviceId）が付く。</li>
     * </ol>
     */
    @Override
    public void start(ScanRequest request) throws SourceAdapterException {
        // ① オプションの変換と検証
        TriggerSettings settings;
        try {
            settings = new TriggerSettings(request.getIntervalMs(), request.getErrorRate(), request.getLinkLossRate());
        } catch (IllegalArgumentException e) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", e.getMessage());
        }
        // ② 開始
        try {
            sdk.startTrigger(
                settings,
                new TriggerListener() {
                    /** 1 件読めた → 端末カメラと同じ形（ScanResultDto）にして知らせる。deviceId 付き */
                    @Override
                    public void onDecoded(DecodedData data) {
                        events.onResult(BleResultMapper.toDto(data));
                    }

                    /** 一時的に読めなかった。SDK の理由を、端末カメラと同じエラーコードに直す */
                    @Override
                    public void onDecodeFailed(String reason) {
                        events.onError(ScannerSource.EXTERNAL, BleResultMapper.toErrorCode(reason), "一時的に読み取れませんでした");
                    }

                    /**
                     * 読み取りが始まった / 止まった。SDK は boolean で知らせてくるので、共通の名前に直す。
                     * stopTrigger・disconnect・電波切れのどれで止まっても、ここに false が届く。
                     */
                    @Override
                    public void onTriggerActive(boolean active) {
                        events.onStateChange(ScannerSource.EXTERNAL, active ? "scanning" : "stopped");
                    }
                }
            );
        } catch (BleCameraException e) {
            // E_NOT_INITIALIZED / E_NOT_CONNECTED / E_ALREADY_SCANNING（SDK の BUSY）
            throw toException(e);
        }
    }

    /** 読み取りを止める。接続は切らない。読み取っていなければ何もしない。 */
    @Override
    public void stop() {
        sdk.stopTrigger();
    }

    @Override
    public boolean isScanning() {
        return sdk.isTriggerActive();
    }

    /**
     * アプリが裏に回ったとき。読み取りと「探す」は止めるが、BLE の接続は保つ。
     * つなぎ直しは数秒かかることがあり、現場で毎回待たされると使いにくいため。
     * 電池や SDK の制約で切りたい場合は、ここで disconnect() を呼ぶように変える。
     */
    @Override
    public void pause() {
        sdk.stopTrigger();
        sdk.stopDiscovery();
    }

    /** アプリが終わるとき。探すのをやめ、切断する（読み取り中なら SDK が先に止める）。 */
    @Override
    public void close() {
        sdk.stopDiscovery();
        sdk.disconnect();
    }

    /** SDK の例外を、プラグイン共通の例外（JS に出すエラーコード）に直す。 */
    private static SourceAdapterException toException(BleCameraException e) {
        return new SourceAdapterException(BleResultMapper.toErrorCode(e.getReason()), e.getMessage());
    }
}
