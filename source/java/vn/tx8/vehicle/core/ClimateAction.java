package vn.tx8.vehicle.core;

/** Buttons from the TX8 CAN UI for the two MG HS RZC profiles. */
public enum ClimateAction {
    LEFT_DOWN(Metric.HVAC_LEFT, 1, 2),
    LEFT_UP(Metric.HVAC_LEFT, 1, 1),
    RIGHT_DOWN(Metric.HVAC_RIGHT, 21, 2),
    RIGHT_UP(Metric.HVAC_RIGHT, 21, 1),
    FAN_DOWN(Metric.HVAC_FAN, 4, 2),
    FAN_UP(Metric.HVAC_FAN, 4, 1),
    TOGGLE_AC(Metric.HVAC_AC, 8, 1);

    public final Metric metric;
    public final int button;
    public final int press;

    ClimateAction(Metric metric, int button, int press) {
        this.metric = metric;
        this.button = button;
        this.press = press;
    }

    public boolean canAdjust(TelemetryStore.Reading reading) {
        if (reading == null || reading.source != TelemetryStore.Source.CAN) return false;
        double value = reading.value;
        switch (this) {
            case LEFT_DOWN:
            case RIGHT_DOWN: return value != -2;
            case LEFT_UP:
            case RIGHT_UP: return value != -3;
            case FAN_DOWN: return value > 0;
            default: return true;
        }
    }
}
