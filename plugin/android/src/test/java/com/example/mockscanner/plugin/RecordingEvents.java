package com.example.mockscanner.plugin;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

/** アダプターが送るイベントを記録する偽物（テスト共通）。 */
final class RecordingEvents implements ScannerEvents {

    final List<ScanResultDto> results = new CopyOnWriteArrayList<>();
    final List<String> errorCodes = new CopyOnWriteArrayList<>();
    /** "source:state" の形で記録する */
    final List<String> states = new CopyOnWriteArrayList<>();
    final List<DeviceDto> devices = new CopyOnWriteArrayList<>();
    /** "state:reason" の形で記録する（reason がなければ "state"） */
    final List<String> connections = new CopyOnWriteArrayList<>();
    final CountDownLatch firstResult = new CountDownLatch(1);
    final CountDownLatch firstError = new CountDownLatch(1);
    final CountDownLatch discoveryFinished = new CountDownLatch(1);
    final CountDownLatch connected = new CountDownLatch(1);
    final CountDownLatch disconnected = new CountDownLatch(1);

    @Override
    public void onResult(ScanResultDto r) {
        results.add(r);
        firstResult.countDown();
    }

    @Override
    public void onError(String source, String code, String message) {
        errorCodes.add(code);
        firstError.countDown();
    }

    @Override
    public void onStateChange(String source, String state) {
        states.add(source + ":" + state);
    }

    @Override
    public void onDeviceFound(DeviceDto device) {
        devices.add(device);
    }

    @Override
    public void onDiscoveryFinished() {
        discoveryFinished.countDown();
    }

    @Override
    public void onConnectionStateChange(String state, String deviceId, String reason) {
        connections.add(reason == null ? state : state + ":" + reason);
        if ("connected".equals(state)) {
            connected.countDown();
        }
        if ("disconnected".equals(state)) {
            disconnected.countDown();
        }
    }

    String lastState() {
        return states.get(states.size() - 1);
    }
}
