package vn.tx8.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.EnumMap;
import vn.tx8.vehicle.VehicleData;
import vn.tx8.vehicle.VehicleService;
import vn.tx8.vehicle.core.ClimateAction;
import vn.tx8.vehicle.core.Metric;
import vn.tx8.vehicle.core.TelemetryStore;

/** Dashboard controls show the most recent CAN state even when changes are unavailable. */
final class ClimateBar extends LinearLayout {
    private static final long RESPONSE_MS = 2500;
    private final ThemePalette theme;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final EnumMap<Metric,TextView> values = new EnumMap<>(Metric.class);
    private final EnumMap<ClimateAction,View> buttons = new EnumMap<>(ClimateAction.class);
    private ClimateAction pending;
    private TelemetryStore.Reading before;
    private long deadline, requestId;
    private boolean active;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            if (active) handler.postDelayed(this, pending == null ? 600 : 150);
        }
    };

    ClimateBar(Context context, ThemePalette palette) {
        super(context);
        theme = palette;
        preferences = context.getSharedPreferences("tx8_home", 0);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(5), dp(4), dp(5), dp(4));
        setBackground(surface(theme.surface, theme.border, 18));
        addStep("Trái", "nhiệt độ trái", ClimateAction.LEFT_DOWN, ClimateAction.LEFT_UP);
        addStep("Phải", "nhiệt độ phải", ClimateAction.RIGHT_DOWN, ClimateAction.RIGHT_UP);
        addStep("Quạt", "cấp quạt", ClimateAction.FAN_DOWN, ClimateAction.FAN_UP);
        LinearLayout ac = caption("A/C", Metric.HVAC_AC);
        addView(ac, new LayoutParams(0, -1, .62f));
        configure(ac, ClimateAction.TOGGLE_AC, "Bật hoặc tắt A/C");
        refresh();
    }

    private void addStep(String title, String control, ClimateAction down, ClimateAction up) {
        LinearLayout group = new LinearLayout(getContext());
        group.setGravity(Gravity.CENTER_VERTICAL);
        group.addView(step("−", "Giảm " + control, down), new LayoutParams(dp(41), -1));
        group.addView(caption(title, down.metric), new LayoutParams(0, -1, 1));
        group.addView(step("+", "Tăng " + control, up), new LayoutParams(dp(41), -1));
        addView(group, new LayoutParams(0, -1, 1));
        View divider = new View(getContext());
        divider.setBackgroundColor(theme.border);
        LayoutParams line = new LayoutParams(dp(1), dp(30));
        line.setMargins(dp(3), 0, dp(3), 0);
        addView(divider, line);
    }

    private LinearLayout caption(String title, Metric metric) {
        LinearLayout label = new LinearLayout(getContext());
        label.setOrientation(VERTICAL);
        label.setGravity(Gravity.CENTER);
        label.addView(text(title, 11, theme.secondary));
        TextView value = text("—", 16, theme.text);
        value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        value.setFontFeatureSettings("tnum");
        label.addView(value);
        values.put(metric,value);
        return label;
    }

    private TextView step(String title, String description, ClimateAction action) {
        TextView button = text(title, 21, theme.text);
        configure(button, action, description);
        return button;
    }

    private void configure(View button, ClimateAction action, String description) {
        button.setContentDescription(description);
        button.setOnClickListener(v -> adjust(action));
        UiMotion.feedback(button, theme, 12, .96f);
        buttons.put(action, button);
    }

    private TextView text(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine();
        view.setIncludeFontPadding(false);
        return view;
    }

    private GradientDrawable surface(int fill, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), border);
        return drawable;
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    void start() {
        if (active) return;
        active = true;
        tick.run();
    }

    void stop() {
        active = false;
        pending = null;
        requestId++;
        handler.removeCallbacks(tick);
    }

    private TelemetryStore.Reading reading(Metric metric) {
        String mode = preferences.getString("vehicle_source", "auto");
        return VehicleData.STORE.get(metric, mode);
    }

    private void adjust(ClimateAction action) {
        TelemetryStore.Reading current = reading(action.metric);
        if (!active || !isShown() || pending != null || !action.canAdjust(current)) return;
        long attempt = ++requestId;
        if (!VehicleService.requestClimate(action, sent -> {
            if (attempt == requestId && !sent) {
                pending = null;
                notifyUser("CAN điều hòa chưa sẵn sàng");
                refresh();
            }
        })) {
            notifyUser("CAN điều hòa chưa sẵn sàng");
            refresh();
            return;
        }
        pending = action;
        before = current;
        deadline = SystemClock.elapsedRealtime() + RESPONSE_MS;
        refresh();
    }

    private void refresh() {
        boolean writable = VehicleService.climateWritable();
        if (pending != null) {
            TelemetryStore.Reading updated = reading(pending.metric);
            if (!writable || updated == null || updated.value != before.value) {
                pending = null;
            } else if (SystemClock.elapsedRealtime() >= deadline) {
                pending = null;
                notifyUser("TX8 chưa phản hồi thay đổi điều hòa");
            }
        }
        for (Metric metric : values.keySet()) {
            TelemetryStore.Reading reading = reading(metric);
            TextView value = values.get(metric);
            String label = label(metric, reading);
            if (!label.contentEquals(value.getText())) value.setText(label);
            if (metric == Metric.HVAC_AC)
                value.setTextColor(reading != null && reading.value == 1 ? theme.accent : theme.text);
        }
        for (ClimateAction action : buttons.keySet()) {
            View button = buttons.get(action);
            boolean enabled = writable && pending == null && action.canAdjust(reading(action.metric));
            button.setEnabled(enabled);
            if (action != ClimateAction.TOGGLE_AC) button.setAlpha(enabled ? 1f : .42f);
        }
    }

    private String label(Metric metric, TelemetryStore.Reading reading) {
        if (reading == null) return "—";
        int value = (int) reading.value;
        if (metric == Metric.HVAC_AC) return value == 1 ? "Bật" : "Tắt";
        if (metric == Metric.HVAC_FAN) return value == 15 ? "Auto" : String.valueOf(value);
        if (value == -2) return "LO";
        if (value == -3) return "HI";
        return value + "°C";
    }

    private void notifyUser(String message) {
        if (active && isShown()) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }
}
