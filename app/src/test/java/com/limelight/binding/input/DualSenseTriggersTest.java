package com.limelight.binding.input;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;

public class DualSenseTriggersTest {
    @Test
    public void reportLayoutMatchesDualSenseUsbOutput() {
        byte[] left = new byte[11];
        byte[] right = new byte[11];
        for (int i = 0; i < 11; i++) {
            left[i] = (byte) (0x10 + i);
            right[i] = (byte) (0x30 + i);
        }
        byte[] report = DualSenseTriggers.buildReport(left, right);
        assertEquals(48, report.length);
        assertArrayEquals(new byte[]{0x02, 0x0c, 0x40}, Arrays.copyOfRange(report, 0, 3));
        assertArrayEquals(new byte[8], Arrays.copyOfRange(report, 3, 11)); // rumble, audio, mute untouched
        assertArrayEquals(right, Arrays.copyOfRange(report, 11, 22));
        assertArrayEquals(left, Arrays.copyOfRange(report, 22, 33));
        assertArrayEquals(new byte[15], Arrays.copyOfRange(report, 33, 48)); // LEDs untouched
    }
}
