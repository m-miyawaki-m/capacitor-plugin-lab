package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;

import com.example.mockble.sdk.BleDevice;
import com.example.mockble.sdk.DecodedData;
import com.example.mockble.sdk.DisconnectReason;
import com.example.mockble.sdk.LinkState;
import com.example.mockble.sdk.Symbology;
import org.junit.Test;

public class BleResultMapperTest {

    @Test
    public void 形式名は端末カメラと同じ小文字の名前にそろえる() {
        assertEquals("qr", BleResultMapper.toFormatName(Symbology.QR));
        assertEquals("ean13", BleResultMapper.toFormatName(Symbology.EAN13));
        assertEquals("code128", BleResultMapper.toFormatName(Symbology.CODE128));
        assertEquals("datamatrix", BleResultMapper.toFormatName(Symbology.DATA_MATRIX));
    }

    @Test
    public void toDtoはsourceをexternalにしdeviceIdを付ける() {
        ScanResultDto dto = BleResultMapper.toDto(new DecodedData("EXT-1", Symbology.QR, "AA:BB", 0L));
        assertEquals("EXT-1", dto.getValue());
        assertEquals("qr", dto.getFormat());
        assertEquals("1970-01-01T00:00:00.000Z", dto.getScannedAt());
        assertEquals("external", dto.getSource());
        assertEquals("AA:BB", dto.getDeviceId());
    }

    @Test
    public void カメラはdeviceIdと名前と電波の強さになる() {
        DeviceDto d = BleResultMapper.toDto(new BleDevice("AA:BB", "Cam", -50));
        assertEquals("AA:BB", d.getDeviceId());
        assertEquals("Cam", d.getName());
        assertEquals(-50, d.getRssi());
    }

    @Test
    public void 接続状態と理由はJS用の名前になる() {
        assertEquals("connecting", BleResultMapper.toConnectionStateName(LinkState.CONNECTING));
        assertEquals("linkLost", BleResultMapper.toReasonName(DisconnectReason.LINK_LOST));
        assertEquals("requested", BleResultMapper.toReasonName(DisconnectReason.REQUESTED));
    }

    @Test
    public void SDKの理由は共通のエラーコードになる() {
        assertEquals("E_NOT_CONNECTED", BleResultMapper.toErrorCode("NOT_CONNECTED"));
        assertEquals("E_ALREADY_SCANNING", BleResultMapper.toErrorCode("BUSY"));
        assertEquals("E_SENSOR_TIMEOUT", BleResultMapper.toErrorCode("DECODE_TIMEOUT"));
        assertEquals("E_UNKNOWN", BleResultMapper.toErrorCode("SOMETHING_NEW"));
    }
}
