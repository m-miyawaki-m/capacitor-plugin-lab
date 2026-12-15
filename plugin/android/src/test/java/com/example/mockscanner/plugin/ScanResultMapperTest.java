package com.example.mockscanner.plugin;

import static org.junit.Assert.assertEquals;

import com.example.mockscanner.sdk.BarcodeFormat;
import com.example.mockscanner.sdk.ScanResult;
import com.example.mockscanner.sdk.ScannerState;
import org.junit.Test;

public class ScanResultMapperTest {

    @Test
    public void 形式名はJS用の小文字の名前に変換される() {
        assertEquals("qr", ScanResultMapper.toFormatName(BarcodeFormat.QR_CODE));
        assertEquals("ean13", ScanResultMapper.toFormatName(BarcodeFormat.EAN_13));
        assertEquals("code128", ScanResultMapper.toFormatName(BarcodeFormat.CODE_128));
    }

    @Test
    public void 状態名はJS用の小文字の名前に変換される() {
        assertEquals("idle", ScanResultMapper.toStateName(ScannerState.IDLE));
        assertEquals("scanning", ScanResultMapper.toStateName(ScannerState.SCANNING));
        assertEquals("stopped", ScanResultMapper.toStateName(ScannerState.STOPPED));
    }

    @Test
    public void 時刻はUTCのISO8601文字列になる() {
        assertEquals("1970-01-01T00:00:00.000Z", ScanResultMapper.toIso8601Utc(0L));
        assertEquals("2025-12-13T00:00:00.123Z", ScanResultMapper.toIso8601Utc(1765584000123L));
    }

    @Test
    public void toDtoはrawValueをそのままvalueにする() {
        ScanResultDto dto = ScanResultMapper.toDto(new ScanResult("LAB-000123", BarcodeFormat.CODE_128, 0L));
        assertEquals("LAB-000123", dto.getValue());
        assertEquals("code128", dto.getFormat());
        assertEquals("1970-01-01T00:00:00.000Z", dto.getScannedAt());
        assertEquals("builtin", dto.getSource());
        assertEquals(null, dto.getDeviceId());
    }
}
