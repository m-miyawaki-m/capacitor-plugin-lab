package com.example.mockble.sdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MockBleCameraSdkTest {

    private static final String KEY = "BLE-LAB-0001";
    private static final String ADDRESS = "AA:BB:CC:00:00:01";

    static final class Recorder implements DiscoveryListener, LinkListener, TriggerListener {
        final List<BleDevice> devices = new CopyOnWriteArrayList<>();
        final List<LinkState> links = new CopyOnWriteArrayList<>();
        final List<DisconnectReason> disconnects = new CopyOnWriteArrayList<>();
        final List<DecodedData> decoded = new CopyOnWriteArrayList<>();
        final List<String> failures = new CopyOnWriteArrayList<>();
        final List<Boolean> active = new CopyOnWriteArrayList<>();
        final CountDownLatch discoveryDone = new CountDownLatch(1);
        final CountDownLatch connected = new CountDownLatch(1);
        final CountDownLatch disconnected = new CountDownLatch(1);
        final CountDownLatch firstDecoded = new CountDownLatch(1);
        final CountDownLatch firstFailure = new CountDownLatch(1);

        @Override
        public void onDeviceFound(BleDevice d) {
            devices.add(d);
        }

        @Override
        public void onDiscoveryFinished() {
            discoveryDone.countDown();
        }

        @Override
        public void onLinkStateChanged(String address, LinkState state) {
            links.add(state);
            if (state == LinkState.CONNECTED) {
                connected.countDown();
            }
        }

        @Override
        public void onDisconnected(String address, DisconnectReason reason) {
            disconnects.add(reason);
            disconnected.countDown();
        }

        @Override
        public void onDecoded(DecodedData data) {
            decoded.add(data);
            firstDecoded.countDown();
        }

        @Override
        public void onDecodeFailed(String reason) {
            failures.add(reason);
            firstFailure.countDown();
        }

        @Override
        public void onTriggerActive(boolean a) {
            active.add(a);
        }
    }

    private MockBleCameraSdk sdk;
    private Recorder rec;

    @BeforeEach
    void setUp() {
        sdk = new MockBleCameraSdk(new Random(1), 20);
        rec = new Recorder();
    }

    @AfterEach
    void tearDown() {
        sdk.disconnect();
        sdk.stopDiscovery();
    }

    private void connect() throws Exception {
        sdk.initialize(KEY);
        sdk.connect(ADDRESS, rec);
        assertTrue(rec.connected.await(3, TimeUnit.SECONDS));
    }

    @Test
    void ライセンスキーがBLEで始まらなければLICENSE_INVALID() {
        BleCameraException e = assertThrows(BleCameraException.class, () -> sdk.initialize("MOCK-LAB-0001"));
        assertEquals("LICENSE_INVALID", e.getReason());
        assertFalse(sdk.isInitialized());
    }

    @Test
    void 未初期化ではNOT_INITIALIZED() {
        BleCameraException e = assertThrows(BleCameraException.class, () -> sdk.connect(ADDRESS, rec));
        assertEquals("NOT_INITIALIZED", e.getReason());
    }

    @Test
    void 探すと3台見つかって終わる() throws Exception {
        sdk.initialize(KEY);
        sdk.startDiscovery(rec);
        assertTrue(rec.discoveryDone.await(3, TimeUnit.SECONDS));
        assertEquals(3, rec.devices.size());
        assertFalse(sdk.isDiscovering());
    }

    @Test
    void 接続するとCONNECTINGのあとCONNECTEDになる() throws Exception {
        connect();
        assertEquals(List.of(LinkState.CONNECTING, LinkState.CONNECTED), rec.links);
        assertEquals(ADDRESS, sdk.getLinkedAddress());
    }

    @Test
    void 知らないアドレスはDEVICE_NOT_FOUND() throws Exception {
        sdk.initialize(KEY);
        BleCameraException e = assertThrows(BleCameraException.class, () -> sdk.connect("00:00:00:00:00:00", rec));
        assertEquals("DEVICE_NOT_FOUND", e.getReason());
    }

    @Test
    void 接続中に別のconnectはALREADY_CONNECTED() throws Exception {
        connect();
        BleCameraException e = assertThrows(BleCameraException.class, () -> sdk.connect(ADDRESS, rec));
        assertEquals("ALREADY_CONNECTED", e.getReason());
    }

    @Test
    void 未接続で読み取るとNOT_CONNECTED() throws Exception {
        sdk.initialize(KEY);
        BleCameraException e = assertThrows(
            BleCameraException.class,
            () -> sdk.startTrigger(new TriggerSettings(100, 0, 0), rec)
        );
        assertEquals("NOT_CONNECTED", e.getReason());
    }

    @Test
    void 読み取ると結果が届き接続先のアドレスが付く() throws Exception {
        connect();
        sdk.startTrigger(new TriggerSettings(100, 0, 0), rec);
        assertTrue(rec.firstDecoded.await(3, TimeUnit.SECONDS));
        assertEquals(ADDRESS, rec.decoded.get(0).getDeviceAddress());
        assertEquals(Boolean.TRUE, rec.active.get(0));
    }

    @Test
    void failureRate1なら読み取り失敗が届き読み取りは続く() throws Exception {
        connect();
        sdk.startTrigger(new TriggerSettings(100, 1, 0), rec);
        assertTrue(rec.firstFailure.await(3, TimeUnit.SECONDS));
        assertTrue(sdk.isTriggerActive());
    }

    @Test
    void linkLossRate1なら読み取りが止まりLINK_LOSTで切断される() throws Exception {
        connect();
        sdk.startTrigger(new TriggerSettings(100, 0, 1), rec);
        assertTrue(rec.disconnected.await(3, TimeUnit.SECONDS));
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), rec.active);
        assertEquals(DisconnectReason.LINK_LOST, rec.disconnects.get(0));
        assertEquals(LinkState.DISCONNECTED, sdk.getLinkState());
        assertNull(sdk.getLinkedAddress());
    }

    @Test
    void disconnectは読み取りを止めてからREQUESTEDで切断する() throws Exception {
        connect();
        sdk.startTrigger(new TriggerSettings(100, 0, 0), rec);
        sdk.disconnect();
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), rec.active);
        assertEquals(DisconnectReason.REQUESTED, rec.disconnects.get(0));
        assertFalse(sdk.isTriggerActive());
    }

    @Test
    void 不正な設定はIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new TriggerSettings(50, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new TriggerSettings(100, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> new TriggerSettings(100, 0, -1));
    }
}
