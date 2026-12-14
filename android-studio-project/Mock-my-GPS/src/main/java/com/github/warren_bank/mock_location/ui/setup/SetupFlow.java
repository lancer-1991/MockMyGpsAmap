package com.github.warren_bank.mock_location.ui.setup;

/** Local setup workflow, 2026-10-29. Only an explicit start request may start a simulation. */
public final class SetupFlow {
    public enum Step { MOCK_APP, PRECISE_LOCATION, LOCATION_SWITCH, OVERLAY, READY }

    public static final class Snapshot {
        public final boolean mockSelected, preciseLocation, locationEnabled, joystickEnabled, overlayAllowed;
        public Snapshot(boolean mockSelected, boolean preciseLocation, boolean locationEnabled,
                        boolean joystickEnabled, boolean overlayAllowed) {
            this.mockSelected = mockSelected;
            this.preciseLocation = preciseLocation;
            this.locationEnabled = locationEnabled;
            this.joystickEnabled = joystickEnabled;
            this.overlayAllowed = overlayAllowed;
        }
        public Step next() {
            if (!mockSelected) return Step.MOCK_APP;
            if (!preciseLocation) return Step.PRECISE_LOCATION;
            if (!locationEnabled) return Step.LOCATION_SWITCH;
            if (joystickEnabled && !overlayAllowed) return Step.OVERLAY;
            return Step.READY;
        }
        public boolean ready() { return next() == Step.READY; }
    }

    private boolean pendingStart;
    public boolean requestStart(Snapshot state) {
        pendingStart = true;
        if (!state.ready()) return false;
        pendingStart = false;
        return true;
    }
    public boolean finishSetup(boolean confirmed, Snapshot state) {
        boolean start = pendingStart && confirmed && state.ready();
        pendingStart = false;
        return start;
    }
    public boolean isStartPending() { return pendingStart; }
    public void cancel() { pendingStart = false; }
}
