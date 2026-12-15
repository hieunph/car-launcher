package vn.tx8.map;

import android.app.Activity;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.app.ActivityManager;
import android.content.Context;
import android.view.Gravity;
import vn.tx8.embed.EmbeddedMapView;

/** Map is entirely local/native; the optional media pane retains its existing bridge. */
public final class HomeMapHost extends FrameLayout {
    public static final String MAP = "maplibre";
    private final Activity activity;
    private final NativeMapPane nativeMap;
    private EmbeddedMapView media;
    private String selected = MAP;
    private boolean resumed;
    private int background, foreground;
    public HomeMapHost(Activity activity, String target) {
        super(activity); this.activity = activity;
        ActivityManager manager = (ActivityManager)activity.getSystemService(Context.ACTIVITY_SERVICE);
        boolean supported = manager != null && manager.getDeviceConfigurationInfo().reqGlEsVersion >= 0x30000;
        nativeMap = supported ? new NativeMapPane(activity) : null;
        if (nativeMap != null) addView(nativeMap, new LayoutParams(-1, -1));
        else {
            TextView error = new TextView(activity); error.setGravity(Gravity.CENTER);error.setPadding(32,32,32,32);error.setTextSize(16);
            error.setText("Bản đồ cần OpenGL ES 3.0 trở lên.\nThiết bị đang cấp OpenGL ES 2.\nKiểm tra driver hoặc cấu hình GPU của màn hình.");
            error.setTextColor(0xff8196a7);addView(error,new LayoutParams(-1,-1));
        }
        selectPackage(target);
    }
    public void selectPackage(String target) {
        if (MAP.equals(target)) {
            selected = MAP;
            if (media != null) { media.setVisibility(GONE); }
            if(nativeMap!=null){nativeMap.setVisibility(VISIBLE); if (resumed) nativeMap.resume();}
        } else if (target.equals("com.google.android.youtube") || target.equals("com.google.android.apps.youtube.music")) {
            selected = target; if(nativeMap!=null){nativeMap.stop(); nativeMap.setVisibility(GONE);}
            if (media == null) { media = new EmbeddedMapView(activity, target);media.setColors(background,foreground); addView(media, new LayoutParams(-1, -1)); }
            media.setVisibility(VISIBLE); media.selectPackage(target); if (resumed) media.resume();
        } else throw new IllegalArgumentException("Unsupported Home pane: " + target);
    }
    public String appName() { return MAP.equals(selected) ? "Bản đồ" : media.appName(); }
    public void setColors(int background, int foreground) {
        this.background=background;this.foreground=foreground;setBackgroundColor(background);
        if(nativeMap!=null)nativeMap.applyTheme(activity.getSharedPreferences("tx8_home", 0).getBoolean("light_theme", true));
        if (media != null) media.setColors(background, foreground);
    }
    public void start() { if (nativeMap!=null&&MAP.equals(selected)) nativeMap.start(); }
    public void resume() { resumed = true; if (MAP.equals(selected)) {if(nativeMap!=null)nativeMap.resume();} else media.resume(); }
    public void pause() { resumed = false; if(nativeMap!=null)nativeMap.pause(); }
    public void stop() { if(nativeMap!=null)nativeMap.stop(); }
    public void destroy() { if(nativeMap!=null)nativeMap.destroy(); if (media != null) media.destroy(); }
    public void lowMemory() { if(nativeMap!=null)nativeMap.lowMemory(); }
    public void saveState(Bundle state) { if(nativeMap!=null)nativeMap.saveState(state); }
    public void permissionResult() { if(nativeMap!=null)nativeMap.permissionResult(); }
    public void focusMap() { if (MAP.equals(selected)) {if(nativeMap!=null)nativeMap.requestFocus();} else media.focusMap(); }
    public void back() { if (!MAP.equals(selected)) media.back(); }
    public void documentResult(int request,int result,android.content.Intent data){if(nativeMap!=null)nativeMap.documentResult(request,result,data);}
    public void displayOptions(){if(nativeMap!=null)nativeMap.displayOptions();}
    public void showServices(){if(nativeMap!=null)nativeMap.showServices();}
    public String status() { return nativeMap==null?"Thiết bị cần OpenGL ES 3.0":nativeMap.status(); }
    public void connect() { if (MAP.equals(selected)) {if(nativeMap!=null)nativeMap.retry();} else media.connect(); }
}
