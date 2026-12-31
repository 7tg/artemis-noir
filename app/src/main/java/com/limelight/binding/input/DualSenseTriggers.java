package com.limelight.binding.input;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import com.limelight.LimeLog;

import java.io.FileDescriptor;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Plays the host's adaptive trigger effects on a built-in DualSense.
 *
 * Android has no trigger effect API, but the PlayStation Portal's kernel exposes its own controller's
 * raw HID node as /dev/dualsense. Everywhere else the node is missing (or SELinux denies it) and this
 * class does nothing.
 *
 * The node is opened for each write and closed again: the Portal's hidraw driver touches the HID device
 * in close(), so an fd held while the controller powers off (screen off) would be a use after free.
 */
class DualSenseTriggers {
    static final int EFFECT_SIZE = 11;
    static final int FLAG_RIGHT = 0x04;
    static final int FLAG_LEFT = 0x08;

    private static final String NODE = "/dev/dualsense";
    private static final int REPORT_SIZE = 48;
    private static final int RIGHT_OFFSET = 11;
    private static final int LEFT_OFFSET = 22;
    private static final byte EFFECT_OFF = 0x05;

    private static final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualSenseTriggers");
        t.setDaemon(true);
        return t;
    });

    private byte[] left = effectOff();
    private byte[] right = effectOff();
    private final AtomicReference<byte[]> pending = new AtomicReference<>();

    // Only touched on the writer thread
    private byte[] lastWritten;
    private boolean unavailable;

    static byte[] effectOff() {
        byte[] effect = new byte[EFFECT_SIZE];
        effect[0] = EFFECT_OFF;
        return effect;
    }

    /** DualSense USB output report. Each effect is its type followed by its 10 parameters. */
    static byte[] buildReport(byte[] left, byte[] right) {
        byte[] report = new byte[REPORT_SIZE];
        report[0] = 0x02;
        report[1] = 0x0c; // right + left trigger effect valid
        report[2] = 0x40; // motor power reduction valid; byte 37 stays 0 = full strength
        System.arraycopy(right, 0, report, RIGHT_OFFSET, EFFECT_SIZE);
        System.arraycopy(left, 0, report, LEFT_OFFSET, EFFECT_SIZE);
        return report;
    }

    /** Only the triggers named in eventFlags change; the other one keeps its effect. */
    synchronized void setEffects(byte eventFlags, byte[] left, byte[] right) {
        if ((eventFlags & FLAG_LEFT) != 0) {
            this.left = left;
        }
        if ((eventFlags & FLAG_RIGHT) != 0) {
            this.right = right;
        }
        submit();
    }

    /** Releases both triggers. Call when the stream ends, otherwise the last effect stays on. */
    synchronized void reset() {
        left = effectOff();
        right = effectOff();
        submit();
    }

    private void submit() {
        // Only the newest state matters: a write already queued picks this one up
        if (pending.getAndSet(buildReport(left, right)) == null) {
            writer.execute(() -> write(pending.getAndSet(null)));
        }
    }

    private void write(byte[] report) {
        if (unavailable || Arrays.equals(lastWritten, report)) {
            return;
        }
        // Nothing was played yet, so there is nothing to release
        if (lastWritten == null && report[RIGHT_OFFSET] == EFFECT_OFF && report[LEFT_OFFSET] == EFFECT_OFF) {
            return;
        }
        try {
            FileDescriptor fd = Os.open(NODE, OsConstants.O_WRONLY, 0);
            try {
                Os.write(fd, report, 0, report.length);
            } finally {
                Os.close(fd);
            }
            if (lastWritten == null) {
                LimeLog.info("Adaptive triggers active");
            }
            lastWritten = report;
        } catch (ErrnoException | IOException e) {
            LimeLog.info("Adaptive triggers unavailable: " + e.getMessage());
            unavailable = true;
        }
    }
}
