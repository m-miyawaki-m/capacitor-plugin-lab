package com.example.mockscanner.sdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ScanConfigTest {

    @Test
    void defaultsは1000msと0_1() {
        ScanConfig config = ScanConfig.defaults();
        assertEquals(1000L, config.getIntervalMs());
        assertEquals(0.1, config.getErrorRate(), 1e-9);
    }

    @Test
    void intervalMsが99ならIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new ScanConfig(99, 0.1));
    }

    @Test
    void errorRateが範囲外ならIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new ScanConfig(1000, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new ScanConfig(1000, 1.1));
        assertThrows(IllegalArgumentException.class, () -> new ScanConfig(1000, Double.NaN));
    }

    @Test
    void 境界値の100msと0と1は受け付ける() {
        assertEquals(100L, new ScanConfig(100, 0.0).getIntervalMs());
        assertEquals(1.0, new ScanConfig(100, 1.0).getErrorRate(), 1e-9);
    }
}
