package vn.tx8.home;

import android.graphics.Color;

/** Shared surface and text tokens for every launcher-owned screen. */
public final class ThemePalette {
    public final boolean light;
    public final int background, surface, inset, text, secondary, border, accent;
    public ThemePalette(boolean light, int accent) {
        this.light = light; this.accent = accent;
        background = Color.parseColor(light ? "#F2F3F5" : "#151719");
        surface = Color.parseColor(light ? "#FFFFFF" : "#222528");
        inset = Color.parseColor(light ? "#E9EBEE" : "#2D3135");
        text = Color.parseColor(light ? "#20252B" : "#F2F3F5");
        secondary = Color.parseColor(light ? "#616A74" : "#A5ADB6");
        border = Color.parseColor(light ? "#DDE1E6" : "#363B41");
    }
}
