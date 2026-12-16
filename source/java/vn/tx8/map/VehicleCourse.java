package vn.tx8.map;

import android.location.Location;

/** Keeps the last reliable direction of travel while the vehicle is stopped. */
final class VehicleCourse {
    private static final float MIN_SPEED = 1.4f;
    private static final long MAX_SAMPLE_GAP = 12_000_000_000L;
    private Location anchor;
    private long sampleTime;
    private float bearing = Float.NaN;

    void update(Location fix) {
        if (!NavigationService.precise(fix) || fix.getElapsedRealtimeNanos() <= sampleTime) return;
        sampleTime = fix.getElapsedRealtimeNanos();

        if (fix.hasSpeed() && fix.getSpeed() < MIN_SPEED) {
            anchor = fix;
            return;
        }
        if (fix.hasSpeed() && fix.hasBearing() && Float.isFinite(fix.getBearing())
                && (!fix.hasBearingAccuracy() || fix.getBearingAccuracyDegrees() <= 35)) {
            setBearing(fix.getBearing());
            anchor = fix;
            return;
        }
        if (anchor == null || sampleTime - anchor.getElapsedRealtimeNanos() > MAX_SAMPLE_GAP) {
            anchor = fix;
            return;
        }
        // Wait for movement to exceed the uncertainty of both fixes before using their direction.
        double minimumDistance = Math.max(12, 1.5 * Math.hypot(anchor.getAccuracy(), fix.getAccuracy()));
        if (anchor.distanceTo(fix) >= minimumDistance) {
            setBearing(anchor.bearingTo(fix));
            anchor = fix;
        }
    }

    float bearing() { return bearing; }

    private void setBearing(float value) {
        float next = (value + 360) % 360;
        if (Float.isNaN(bearing) || Math.abs((next - bearing + 540) % 360 - 180) >= 3) bearing = next;
    }
}
