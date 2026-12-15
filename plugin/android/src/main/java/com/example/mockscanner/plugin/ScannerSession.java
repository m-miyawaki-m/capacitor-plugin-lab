package com.example.mockscanner.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 2 つのアダプターをまとめ、「読み取るカメラは常に 1 つ」を守るクラス。
 *
 * <h2>なぜプラグイン本体ではなく、このクラスに書くのか</h2>
 * 「別のカメラで始めるときは、先に今のカメラを止める」という規則は、このアプリの大事な約束で、テストで確かめたい。
 * プラグイン本体（{@link MockScannerPlugin}）は Capacitor に依存していて端末なしでは動かせないので、
 * 規則を Capacitor に依存しないこのクラスに切り出し、JUnit で確かめられるようにしている（ScannerSessionTest）。
 *
 * <h2>排他の流れ（外部カメラで読み取り中に、端末カメラで start した場合）</h2>
 * <pre>
 *   start("builtin")
 *     → external.isScanning() が true なので external.stop()
 *         → SDK から external:stopped が届く（JS へ scanStateChange）
 *     → builtin.start()
 *         → SDK から builtin:scanning が届く（JS へ scanStateChange）
 * </pre>
 * JS には必ず「前のカメラの stopped → 次のカメラの scanning」の順で届く。アプリの store はこの順番を前提にしている。
 *
 * <h2>スレッド</h2>
 * 各メソッドは synchronized。JS からの呼び出し（プラグインのスレッド）と、onPause（UI スレッド）が
 * 同時に来ても、止める・始めるが入り混じらないようにする。
 * SDK のコールバックはこのクラスを呼ばないので、ロックの順番による行き詰まり（デッドロック）は起きない。
 */
public final class ScannerSession {

    /** 登録されたアダプター。順番に意味はない（source の名前で探す）。 */
    private final List<ScannerSourceAdapter> adapters;

    public ScannerSession(ScannerSourceAdapter... adapters) {
        List<ScannerSourceAdapter> list = new ArrayList<>();
        Collections.addAll(list, adapters);
        // 後から増えたり減ったりしないように、変更できないリストにしておく。
        this.adapters = Collections.unmodifiableList(list);
    }

    /**
     * source の名前からアダプターを探す。JS から届いた文字列をそのまま渡してよい。
     *
     * @throws SourceAdapterException E_INVALID_SOURCE（知らない名前、または null）
     */
    public ScannerSourceAdapter get(String source) throws SourceAdapterException {
        for (ScannerSourceAdapter a : adapters) {
            if (a.source().equals(source)) {
                return a;
            }
        }
        throw new SourceAdapterException("E_INVALID_SOURCE", "source は builtin か external を指定してください: " + source);
    }

    public List<ScannerSourceAdapter> all() {
        return adapters;
    }

    /**
     * 指定のカメラで読み取りを始める。他のカメラが読み取り中なら、先に止める（同時には使わない）。
     *
     * <p>指定のカメラ自身がすでに読み取り中なら、アダプターが E_ALREADY_SCANNING を投げる
     * （止めて始め直すことはしない。JS 側は「すでに読み取り中」として画面を合わせる）。
     */
    public synchronized void start(String source, ScanRequest request) throws SourceAdapterException {
        // 先に source を確かめる。知らない名前なら、今のカメラを止める前に失敗させる。
        ScannerSourceAdapter target = get(source);
        for (ScannerSourceAdapter a : adapters) {
            if (a != target && a.isScanning()) {
                a.stop();
            }
        }
        target.start(request);
    }

    /** どのカメラで読み取っていても止める。止まっているカメラには何もしない。 */
    public synchronized void stop() {
        for (ScannerSourceAdapter a : adapters) {
            a.stop();
        }
    }

    /** 読み取り中のカメラの名前。どれも止まっていれば null。 */
    public synchronized String activeSource() {
        for (ScannerSourceAdapter a : adapters) {
            if (a.isScanning()) {
                return a.source();
            }
        }
        return null;
    }

    /** アプリが裏に回ったとき。各アダプターの pause に任せる（外部カメラは接続を保つ）。 */
    public synchronized void pause() {
        for (ScannerSourceAdapter a : adapters) {
            a.pause();
        }
    }

    /** アプリが終わるとき。各アダプターの close に任せる（外部カメラは切断する）。 */
    public synchronized void close() {
        for (ScannerSourceAdapter a : adapters) {
            a.close();
        }
    }
}
