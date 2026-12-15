package com.example.mockscanner.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 2 つのアダプターをまとめ、「読み取るカメラは常に 1 つ」を守る。
 * 別のカメラで読み取りを始めるときは、先に今のカメラを止める（同時には使わない前提）。
 * Capacitor には依存しない（通常の JUnit でテストできる）。
 */
public final class ScannerSession {

    private final List<ScannerSourceAdapter> adapters;

    public ScannerSession(ScannerSourceAdapter... adapters) {
        List<ScannerSourceAdapter> list = new ArrayList<>();
        Collections.addAll(list, adapters);
        this.adapters = Collections.unmodifiableList(list);
    }

    /** source の名前からアダプターを探す。知らない名前なら E_INVALID_SOURCE。 */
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

    /** 他のカメラが読み取り中なら止めてから、指定のカメラで読み取りを始める。 */
    public synchronized void start(String source, ScanRequest request) throws SourceAdapterException {
        ScannerSourceAdapter target = get(source);
        for (ScannerSourceAdapter a : adapters) {
            if (a != target && a.isScanning()) {
                a.stop();
            }
        }
        target.start(request);
    }

    /** どのカメラで読み取っていても止める。 */
    public synchronized void stop() {
        for (ScannerSourceAdapter a : adapters) {
            a.stop();
        }
    }

    /** 読み取り中のカメラ。なければ null */
    public synchronized String activeSource() {
        for (ScannerSourceAdapter a : adapters) {
            if (a.isScanning()) {
                return a.source();
            }
        }
        return null;
    }

    public synchronized void pause() {
        for (ScannerSourceAdapter a : adapters) {
            a.pause();
        }
    }

    public synchronized void close() {
        for (ScannerSourceAdapter a : adapters) {
            a.close();
        }
    }
}
