package vn.tx8.home;

import android.graphics.Color;

/** Shared surface and text tokens for every launcher-owned screen. */
public final class ThemePalette {
    public final boolean light;
    public final int background, surface, inset, text, secondary, border, accent;
    public ThemePalette(boolean light, int accent) {
        this.light = light; this.accent = accent;
        background = Color.parseColor(light ? "#EDF1F4" : "#0D141B");
        surface = Color.parseColor(light ? "#FBFCFD" : "#17212B");
        inset = Color.parseColor(light ? "#E6ECF1" : "#233240");
        text = Color.parseColor(light ? "#182630" : "#F1F6FA");
        secondary = Color.parseColor(light ? "#5B6B78" : "#ABBDCB");
        border = Color.parseColor(light ? "#D8E1E8" : "#2B3E4D");
    }
}
