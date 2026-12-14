package com.locationlab.fixedpoint;

import java.util.ArrayList;
import java.util.List;

/** Provider lifecycle and timestamps, independent of Android so failures can be tested. */
public final class MockEngine {
    public static final String[] PROVIDERS = {"gps", "network", "fused"};

    public static final class Point {
        public final double latitude;
        public final double longitude;
        public final float accuracy;

        public Point(double latitude, double longitude, float accuracy) {
            if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
                throw new IllegalArgumentException("纬度必须在 -90 到 90 之间");
            }
            if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
                throw new IllegalArgumentException("经度必须在 -180 到 180 之间");
            }
            if (!Float.isFinite(accuracy) || accuracy < 1 || accuracy > 1000) {
                throw new IllegalArgumentException("精度必须在 1 到 1000 米之间");
            }
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracy = accuracy;
        }
    }

    public interface Clock {
        long wallMillis();
        long elapsedNanos();
    }

    public interface Port {
        void add(String provider) throws Exception;
        void enable(String provider) throws Exception;
        void publish(String provider, Point point, long wallMillis, long elapsedNanos) throws Exception;
        void remove(String provider) throws Exception;
    }

    private final Port port;
    private final Clock clock;
    private final List<String> installed = new ArrayList<>();
    private Point point;
    private boolean running;
    private long ticks;
    private long lastElapsedNanos;

    public MockEngine(Port port, Clock clock) {
        this.port = port;
        this.clock = clock;
    }

    public void start(Point point) throws Exception {
        stop();
        this.point = point;
        ticks = 0;
        lastElapsedNanos = 0;
        try {
            for (String provider : PROVIDERS) {
                port.add(provider);
                installed.add(provider);
                port.enable(provider);
            }
            running = true;
            tick();
        } catch (Exception failure) {
            cleanup(failure);
            throw failure;
        }
    }

    public void tick() throws Exception {
        if (!running) return;
        try {
            long wall = clock.wallMillis();
            long elapsed = clock.elapsedNanos();
            if (elapsed <= 0 || elapsed < lastElapsedNanos) {
                throw new IllegalStateException("系统单调时钟异常，已停止模拟定位");
            }
            for (String provider : PROVIDERS) {
                port.publish(provider, point, wall, elapsed);
            }
            lastElapsedNanos = elapsed;
            ticks++;
        } catch (Exception failure) {
            cleanup(failure);
            throw failure;
        }
    }

    public void stop() throws Exception {
        Exception failure = new Exception("部分模拟定位来源未能恢复，请检查开发者选项");
        cleanup(failure);
        if (failure.getSuppressed().length > 0) throw failure;
    }

    private void cleanup(Exception primary) {
        running = false;
        // Attempt every cleanup even when the first provider fails to remove.
        List<String> remaining = new ArrayList<>();
        for (int i = installed.size() - 1; i >= 0; i--) {
            String provider = installed.get(i);
            try {
                port.remove(provider);
            } catch (Exception failure) {
                remaining.add(provider);
                primary.addSuppressed(failure);
            }
        }
        installed.clear();
        installed.addAll(remaining);
    }

    public boolean isRunning() { return running; }
    public long ticks() { return ticks; }
    public Point point() { return point; }
}
