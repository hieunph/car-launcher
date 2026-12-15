package vn.tx8.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.view.inputmethod.EditorInfo;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import vn.tx8.map.HomeMapHost;

public class HomeActivity extends Activity {
    private int BG, PANEL, WHITE, MUTED, BORDER;
    private ThemePalette theme;
    private static final Locale VI = new Locale("vi", "VN");
    private static final String[] SLOT_IDS = {"maps", "music", "phone", "youtube", "carlink", "radio"};
    private static final String[] TITLES = {"Bản đồ", "Âm nhạc", "Điện thoại", "YouTube", "Car Link", "Radio"};
    private static final String[][] PACKAGES = {
        {"com.waze"},
        {"com.google.android.apps.youtube.music"},
        {"com.google.android.dialer", "com.android.dialer"},
        {"com.google.android.youtube"}, {}, {}
    };
    private static final String[][] WORDS = {
        {"maps", "waze", "ban do"}, {"music", "am nhac", "nhac", "spotify", "vlc"},
        {"bluetooth", "dien thoai", "phone", "dialer"}, {"youtube"},
        {"car link", "carlink", "autokit", "zlink", "tlink"}, {"radio", "dai fm"}
    };
    private SharedPreferences preferences;
    private int accent;
    private final List<AppEntry> apps = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock, date, greeting, paneTitle;
    private HomeMapHost mapHost; private View homeRoot; private String panePackage;
    private View homeHeader, homeLeft, homeDock, headerGap, dockGap;
    private TextView expandMap, quickMusic, quickApps;
    private boolean mapExpanded;

    private MediaPanel mediaPanel;
    private VehicleSummary vehicleSummary;
    private VehicleInspector vehicleInspector;
    private final List<View> entranceViews = new ArrayList<>();
    private final List<View> dockButtons = new ArrayList<>();
    private boolean homeVisible;
    // Start the foreground-service deadline only after synchronous Home/renderer setup.
    private final Runnable connectVehicle = () -> {if(homeVisible&&!isFinishing()&&!isDestroyed())vn.tx8.vehicle.VehicleService.ensure(this);};
    private String navigationQuery = "";
    private final Runnable tick = new Runnable() {
        @Override public void run() { updateClock(); handler.postDelayed(this, 60000 - System.currentTimeMillis() % 60000); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("tx8_home", MODE_PRIVATE);
        accent = preferences.getInt("accent", Color.rgb(222, 61, 72));
        mapExpanded=preferences.getBoolean("map_expanded",false);
        applyTheme();
        if (!preferences.getBoolean("mg_hs_2021_profile", false)) {
            accent = Color.rgb(222, 61, 72);
            preferences.edit().putBoolean("mg_hs_2021_profile", true).putInt("accent", accent).commit();
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setNavigationBarColor(BG);
    }

    private void applyTheme() {
        theme = new ThemePalette(preferences.getBoolean("light_theme", true), accent);
        BG = theme.background; PANEL = theme.surface; WHITE = theme.text; MUTED = theme.secondary; BORDER = theme.border;
        setTheme(getResources().getIdentifier(theme.light ? "AppThemeLight" : "AppTheme", "style", getPackageName()));
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(theme.light ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }

    @Override protected void onResume() {
        super.onResume(); homeVisible=true; loadApps();
        if(homeRoot==null)buildHome(); else {if(vehicleInspector==null||!vehicleInspector.isShowing()){if(mediaPanel!=null)mediaPanel.start();if(vehicleSummary!=null)vehicleSummary.start();}if(mapHost!=null)mapHost.resume();}
        if(mapHost!=null)mapHost.resume(); handler.removeCallbacks(tick);handler.post(tick);handler.removeCallbacks(connectVehicle);handler.post(connectVehicle);
    }
    @Override protected void onStart() { super.onStart(); if(mapHost!=null)mapHost.start(); }
    @Override protected void onPause() { if(mapHost!=null)mapHost.pause(); homeVisible = false; finishEntrance(); handler.removeCallbacks(tick);handler.removeCallbacks(connectVehicle); if (mediaPanel != null) mediaPanel.stop();if(vehicleSummary!=null)vehicleSummary.stop(); super.onPause(); }
    @Override protected void onStop() { if(mapHost!=null)mapHost.stop(); super.onStop(); }
    @Override protected void onDestroy() { if(vehicleInspector!=null)vehicleInspector.dismiss();if (mapHost != null) mapHost.destroy(); super.onDestroy(); }
    @Override public void onBackPressed() { if(mapExpanded&&HomeMapHost.MAP.equals(panePackage)){mapExpanded=false;applyMapExpansion();}else if(mapHost!=null) mapHost.back(); }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if("vn.tx8.map.OPEN".equals(intent.getAction())&&mapHost!=null)openEmbedded(HomeMapHost.MAP);}
    private void applyMapExpansion(){
        boolean expanded=mapExpanded&&HomeMapHost.MAP.equals(panePackage);
        if(homeHeader==null)return;
        for(View v:new View[]{homeHeader,homeLeft,homeDock,headerGap,dockGap})v.setVisibility(expanded?View.GONE:View.VISIBLE);
        ((View)homeRoot).setPadding(dp(expanded?12:24),dp(expanded?10:18),dp(expanded?12:24),dp(12));
        expandMap.setText(expanded?"Thu gọn ↙":"Mở rộng ↗");expandMap.setContentDescription(expanded?"Thu gọn bản đồ":"Mở rộng bản đồ");
        expandMap.setVisibility(HomeMapHost.MAP.equals(panePackage)?View.VISIBLE:View.GONE);
        quickMusic.setVisibility(expanded?View.VISIBLE:View.GONE);quickApps.setVisibility(expanded?View.VISIBLE:View.GONE);
        preferences.edit().putBoolean("map_expanded",mapExpanded).apply();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView text(String value, float size, int color) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setFontFeatureSettings("kern"); view.setIncludeFontPadding(false);
        return view;
    }
    private void medium(TextView view) { view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); }
    private LinearLayout column() { LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout; }
    private LinearLayout row() { LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.HORIZONTAL); layout.setGravity(Gravity.CENTER_VERTICAL); return layout; }
    private GradientDrawable surface(int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(1), stroke);
        return drawable;
    }
    private void clickable(View view, int color, int stroke, int radius) {
        view.setBackground(surface(color, stroke, radius));
        UiMotion.feedback(view, theme, radius, .985f);
        view.setClickable(true); view.setFocusable(true);
    }
    private LinearLayout.LayoutParams lp(int width, int height) { return new LinearLayout.LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height)); }
    private void space(LinearLayout parent, int size) { parent.addView(new View(this), lp(1, size)); }

    private void buildHome() {
        if(mapHost!=null){mapHost.pause();mapHost.stop();}
        finishEntrance(); dockButtons.clear();
        applyTheme();
        if (mediaPanel != null) mediaPanel.stop();
        if(vehicleSummary!=null)vehicleSummary.stop();
        LinearLayout root = column(); root.setPadding(dp(24), dp(18), dp(24), dp(12)); root.setBackgroundColor(BG);
        LinearLayout header=row();homeHeader=header;
        LinearLayout profile=row();profile.setPadding(dp(4),0,dp(16),0);profile.setOnClickListener(v->showVehicleInfo());profile.setContentDescription("MG HS. Mở thông tin xe");UiMotion.feedback(profile,theme,14,.99f);
        ImageView logo=new ImageView(this);logo.setImageResource(getResources().getIdentifier("mg_logo","drawable",getPackageName()));logo.setColorFilter(WHITE);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);profile.addView(logo,lp(36,36));
        LinearLayout brand=column();LinearLayout.LayoutParams brandSize=new LinearLayout.LayoutParams(-2,-2);brandSize.leftMargin=dp(12);profile.addView(brand,brandSize);TextView name=text("MG HS",18,WHITE);medium(name);brand.addView(name);TextView eyebrow=text("KHÔNG GIAN LÁI",9,MUTED);eyebrow.setLetterSpacing(.14f);eyebrow.setPadding(0,dp(5),0,0);brand.addView(eyebrow);header.addView(profile,lp(-2,56));
        header.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));date=text("",12,MUTED);header.addView(date);clock=text("",30,WHITE);clock.setTypeface(Typeface.create("sans-serif-medium",0));clock.setFontFeatureSettings("tnum");LinearLayout.LayoutParams clockSize=new LinearLayout.LayoutParams(-2,-2);clockSize.leftMargin=dp(24);header.addView(clock,clockSize);root.addView(header,lp(-1,56));greeting=null;entranceViews.add(header);space(root,16);headerGap=root.getChildAt(root.getChildCount()-1);
        LinearLayout main = row(); main.setGravity(Gravity.TOP); root.addView(main, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout left = column();homeLeft=left; LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, -1, .35f); leftParams.rightMargin = dp(20); main.addView(left, leftParams);
        vehicleSummary=new VehicleSummary(this,theme,()->showVehicleInfo());left.addView(vehicleSummary,new LinearLayout.LayoutParams(-1,0,1));if(homeVisible)vehicleSummary.start();
        space(left,12);
        AppEntry music = resolveSlot(1); mediaPanel = new MediaPanel(this, theme, music == null ? "com.google.android.apps.youtube.music" : music.component.getPackageName(), pkg -> openMedia(pkg)); left.addView(mediaPanel, lp(-1, 184)); if (homeVisible) mediaPanel.start();

        entranceViews.add(vehicleSummary); entranceViews.add(mediaPanel);
        LinearLayout right=column();main.addView(right,new LinearLayout.LayoutParams(0,-1,.65f));
        LinearLayout workspace=column();workspace.setBackground(surface(PANEL,BORDER,24));workspace.setClipToOutline(true);workspace.setPadding(dp(1),dp(1),dp(1),dp(1));right.addView(workspace,new LinearLayout.LayoutParams(-1,0,1));
        if(panePackage==null)panePackage=mapPackage();
        if(mapHost==null)mapHost=new HomeMapHost(this,panePackage);
        mapHost.selectPackage(panePackage); mapHost.setColors(PANEL,MUTED);
        LinearLayout paneHeader=row();paneHeader.setPadding(dp(12),dp(2),dp(8),dp(2));
        paneTitle=text(mapHost.appName(),12,WHITE);medium(paneTitle);paneTitle.setSingleLine();paneTitle.setEllipsize(TextUtils.TruncateAt.END);paneHeader.addView(paneTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView choose=text("Đổi ứng dụng",11,WHITE);choose.setGravity(Gravity.CENTER);clickable(choose,theme.inset,Color.TRANSPARENT,10);choose.setOnClickListener(v->choosePane());paneHeader.addView(choose,lp(100,36));
        quickMusic=text("♫ Nhạc",12,WHITE);quickMusic.setGravity(Gravity.CENTER);quickMusic.setOnClickListener(v->openSlot(1));paneHeader.addView(quickMusic,lp(80,44));
        quickApps=text("Ứng dụng",12,WHITE);quickApps.setGravity(Gravity.CENTER);quickApps.setOnClickListener(v->showApps(null));paneHeader.addView(quickApps,lp(84,44));
        expandMap=text("Mở rộng ↗",12,WHITE);expandMap.setGravity(Gravity.CENTER);clickable(expandMap,theme.inset,Color.TRANSPARENT,10);expandMap.setOnClickListener(v->{mapExpanded=!mapExpanded;applyMapExpansion();});paneHeader.addView(expandMap,lp(104,44));
        workspace.addView(paneHeader,lp(-1,48));
        FrameLayout mapArea=new FrameLayout(this);workspace.addView(mapArea,new LinearLayout.LayoutParams(-1,0,1));
        if(mapHost.getParent() instanceof ViewGroup)((ViewGroup)mapHost.getParent()).removeView(mapHost);
        mapArea.addView(mapHost,new FrameLayout.LayoutParams(-1,-1));
        if(preferences.getBoolean("speed_warning_widget",true)){space(right,12);SpeedWarningCard warning=new SpeedWarningCard(this,theme,()->showSpeedWarning());right.addView(warning,lp(-1,100));entranceViews.add(warning);}
        space(root, 14);dockGap=root.getChildAt(root.getChildCount()-1); LinearLayout dock = row();homeDock=dock; dock.setPadding(dp(6), dp(4), dp(6), dp(4)); dock.setBackground(surface(PANEL, BORDER, 20));
        dock.addView(dockButton(mapPackage().equals("com.waze")?"waze":"maps", mapLabel(), mapPackage(), () -> openEmbedded(mapPackage())), new LinearLayout.LayoutParams(0, dp(58), 1));
        dock.addView(dockButton("music", music == null ? "YouTube Music" : music.label, music == null ? "com.google.android.apps.youtube.music" : music.component.getPackageName(), () -> openSlot(1)), new LinearLayout.LayoutParams(0, dp(58), 1));
        AppEntry phone = resolveSlot(2), youtube = resolveSlot(3);
        dock.addView(dockButton("phone", "Điện thoại", phone == null ? null : phone.component.getPackageName(), () -> openSlot(2)), new LinearLayout.LayoutParams(0, dp(58), 1));
        dock.addView(dockButton("youtube", "YouTube", youtube == null ? null : youtube.component.getPackageName(), () -> openSlot(3)), new LinearLayout.LayoutParams(0, dp(58), 1));
        dock.addView(dockButton("apps", "Ứng dụng", null, () -> showApps(null)), new LinearLayout.LayoutParams(0, dp(58), 1));
        dock.addView(dockButton("settings", "Cài đặt", null, () -> showSettings()), new LinearLayout.LayoutParams(0, dp(58), 1)); root.addView(dock, lp(-1, 72));
        root.setFocusableInTouchMode(true); root.requestFocus(); setContentView(root); homeRoot=root;applyMapExpansion(); if(homeVisible)mapHost.resume(); updateClock();
        updateDockSelection(); entranceViews.add(dock);
        for(int i=0;i<entranceViews.size();i++)UiMotion.enter(entranceViews.get(i),i*24L);
    }
    private void finishEntrance(){for(View view:entranceViews)UiMotion.finishEntrance(view);entranceViews.clear();}
    private void updateDockSelection(){
        if(paneTitle!=null&&mapHost!=null)paneTitle.setText(mapHost.appName());
        for(View view:dockButtons){
            boolean selected=view.getTag()!=null&&view.getTag().equals(panePackage);view.setSelected(selected);
            TextView caption=(TextView)((ViewGroup)view).getChildAt(((ViewGroup)view).getChildCount()-1);
            caption.setTextColor(selected?accent:MUTED);
            if(((ViewGroup)view).getChildAt(0) instanceof IconView)((IconView)((ViewGroup)view).getChildAt(0)).tint(selected?accent:WHITE);
            view.setContentDescription(caption.getText()+(selected?". Đã chọn cho khung Home":""));
        }
    }
    private View dockButton(String icon, String label, String pkg, Runnable action) {
        LinearLayout item = column(); item.setGravity(Gravity.CENTER); clickable(item, Color.TRANSPARENT, Color.TRANSPARENT, 16);
        item.setTag(pkg);dockButtons.add(item);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        int tint=Color.argb(theme.light?18:30,Color.red(accent),Color.green(accent),Color.blue(accent));
        states.addState(new int[]{android.R.attr.state_focused},surface(theme.inset,accent,16));
        states.addState(new int[]{android.R.attr.state_selected},surface(tint,Color.TRANSPARENT,16));
        states.addState(new int[]{},surface(Color.TRANSPARENT,Color.TRANSPARENT,16));item.setBackground(states);
        item.addView(new IconView(icon,WHITE),lp(24,24));
        space(item, 5); TextView caption = text(label, 11, MUTED); caption.setGravity(Gravity.CENTER); caption.setSingleLine();caption.setEllipsize(TextUtils.TruncateAt.END);item.addView(caption); item.setContentDescription(label); item.setOnClickListener(v -> action.run()); return item;
    }
    private void openSlot(int slot) { AppEntry app = resolveSlot(slot); if (app == null && slot == 1) openMedia("com.google.android.apps.youtube.music"); else if (app == null) Toast.makeText(this, "Chưa chọn ứng dụng. Bạn có thể chọn trong Cài đặt.", Toast.LENGTH_LONG).show(); else launch(app); }
    private void openMapPackage(String pkg, String label) { Intent intent = getPackageManager().getLaunchIntentForPackage(pkg); if (intent == null) missingApp(label, pkg); else try { startActivity(intent); } catch (RuntimeException e) { Toast.makeText(this, "Không mở được " + label, Toast.LENGTH_LONG).show(); } }

    private TextView smallButton(String title, boolean selected) {
        TextView button = text(title, 13, selected ? Color.WHITE : MUTED); button.setGravity(Gravity.CENTER); medium(button); clickable(button, selected ? accent : PANEL, selected ? Color.TRANSPARENT : BORDER, 12); return button;
    }
    private View dockItem(final int slot) {
        LinearLayout item = row(); item.setPadding(dp(18), dp(12), dp(14), dp(12)); clickable(item, PANEL, BORDER, 16); item.addView(new IconView(SLOT_IDS[slot], Color.rgb(190, 204, 221)), lp(27, 27));
        LinearLayout labels = column(); LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(0, -2, 1); labelsParams.leftMargin = dp(14); item.addView(labels, labelsParams); TextView title = text(TITLES[slot], 16, WHITE); medium(title); labels.addView(title); space(labels, 6);
        AppEntry app = resolveSlot(slot); TextView subtitle = text(app == null ? "Chọn ứng dụng" : app.label, 11, MUTED); subtitle.setSingleLine(true); subtitle.setEllipsize(TextUtils.TruncateAt.END); labels.addView(subtitle);
        item.setContentDescription(TITLES[slot] + ". " + (app == null ? "Chọn ứng dụng" : app.label)); item.setOnClickListener(v -> { AppEntry selected = resolveSlot(slot); if (selected == null) showApps(slot); else launch(selected); }); item.setOnLongClickListener(v -> { showApps(slot); return true; }); return item;
    }
    private void missingApp(String label, String pkg) {
        new AlertDialog.Builder(this).setTitle("Chưa cài " + label).setMessage("Cài " + label + " trên màn hình để dùng chức năng này. Sau khi cài xong, mở lại từ launcher.").setPositiveButton("Mở Google Play", (dialog, which) -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))); }
            catch (RuntimeException e) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg))); } catch (RuntimeException ignored) { Toast.makeText(this, "Thiết bị chưa có ứng dụng mở Google Play.", Toast.LENGTH_LONG).show(); } }
        }).setNegativeButton("Đóng", null).show();
    }

    private View railButton(String icon, String label, boolean selected, View.OnClickListener listener) {
        FrameLayout frame = new FrameLayout(this); clickable(frame, selected ? Color.rgb((Color.red(accent) + 40) / 5, (Color.green(accent) + 64) / 5, (Color.blue(accent) + 96) / 5) : Color.TRANSPARENT, Color.TRANSPARENT, 18);
        IconView image = new IconView(icon, selected ? accent : MUTED); frame.addView(image, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER)); frame.setContentDescription(label); frame.setOnClickListener(listener); return frame;
    }

    private View makeTile(int slot) {
        boolean primary = slot == 0; int foreground = primary ? BG : WHITE; int tint = primary ? BG : (slot == 1 ? Color.rgb(149, 183, 255) : slot == 2 ? Color.rgb(120, 220, 192) : slot == 3 ? Color.rgb(224, 175, 255) : slot == 4 ? Color.rgb(255, 191, 125) : Color.rgb(141, 207, 240));
        FrameLayout tile = new FrameLayout(this); clickable(tile, primary ? accent : PANEL, primary ? Color.TRANSPARENT : BORDER, 22);
        LinearLayout interior = column(); interior.setGravity(Gravity.CENTER_VERTICAL); interior.setPadding(dp(24), dp(18), dp(22), dp(18)); tile.addView(interior, new FrameLayout.LayoutParams(-1, -1));
        interior.addView(new IconView(SLOT_IDS[slot], tint), lp(37, 37)); space(interior, 15);
        TextView title = text(TITLES[slot], 22, foreground); medium(title); interior.addView(title); space(interior, 6);
        AppEntry app = resolveSlot(slot); TextView subtitle = text(app == null ? "Chọn ứng dụng" : app.label, 12, primary ? Color.rgb(53, 75, 34) : MUTED); subtitle.setSingleLine(true); subtitle.setEllipsize(TextUtils.TruncateAt.END); interior.addView(subtitle, lp(-1, -2));
        IconView arrow = new IconView("arrow", primary ? Color.rgb(54, 78, 34) : Color.rgb(75, 94, 112)); FrameLayout.LayoutParams arrowParams = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.RIGHT); arrowParams.setMargins(0, dp(22), dp(22), 0); tile.addView(arrow, arrowParams);
        tile.setContentDescription(TITLES[slot] + ". " + (app == null ? "Chọn ứng dụng" : app.label) + ". Nhấn giữ để đổi ứng dụng."); tile.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        tile.setOnClickListener(v -> { AppEntry current = resolveSlot(slot); if (current == null) showApps(slot); else launch(current); }); tile.setOnLongClickListener(v -> { showApps(slot); return true; }); return tile;
    }

    private void updateClock() {
        if (clock == null) return; Date now = new Date(); String clockText = new SimpleDateFormat("HH:mm", VI).format(now); if (!clockText.contentEquals(clock.getText())) clock.setText(clockText);
        String dateText = new SimpleDateFormat("EEEE, d 'tháng' M", VI).format(now); dateText = dateText.substring(0, 1).toUpperCase(VI) + dateText.substring(1); if (!dateText.contentEquals(date.getText())) date.setText(dateText);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); String greetingText = hour < 11 ? "Chào buổi sáng." : hour < 14 ? "Chào buổi trưa." : hour < 18 ? "Chào buổi chiều." : "Chào buổi tối."; if (greeting != null && !greetingText.contentEquals(greeting.getText())) greeting.setText(greetingText);
    }

    private String normalized(String value) { return Normalizer.normalize(value.toLowerCase(VI).replace('đ', 'd'), Normalizer.Form.NFD).replaceAll("\\p{M}", ""); }
    private void loadApps() {
        apps.clear(); Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER); HashSet<String> seen = new HashSet<>();
        for (ResolveInfo info : getPackageManager().queryIntentActivities(query, 0)) {
            if (info.activityInfo.packageName.equals(getPackageName())) continue;
            ComponentName component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
            if (seen.add(component.flattenToString())) apps.add(new AppEntry(info.loadLabel(getPackageManager()).toString(), component, info));
        }
        Collator collator = Collator.getInstance(VI); Collections.sort(apps, (a, b) -> collator.compare(a.label, b.label));
    }
    private AppEntry resolveSlot(int slot) {
        String saved = preferences.getString(SLOT_IDS[slot], null);
        if (saved != null) { for (AppEntry app : apps) if (app.component.flattenToString().equals(saved)) return app; return null; }
        for (String wanted : PACKAGES[slot]) for (AppEntry app : apps) if (app.component.getPackageName().equals(wanted)) return app;
        if (slot == 1) return null;
        for (String wanted : WORDS[slot]) for (AppEntry app : apps) if (normalized(app.label).contains(wanted)) return app;
        return null;
    }
    private String mapPackage(){return HomeMapHost.MAP;}
    private String mapLabel(){return "Bản đồ";}
    private void choosePane(){
        new AlertDialog.Builder(this).setTitle("Không gian Home")
            .setItems(new String[]{"Bản đồ","YouTube Music","YouTube","Google Maps · mở riêng","Waze · mở riêng"},(dialog,index)->{
                if(index==0)openEmbedded(mapPackage());
                else if(index==1)openEmbedded("com.google.android.apps.youtube.music");
                else if(index==2)openEmbedded("com.google.android.youtube");
                else openMapPackage(index==3?"com.google.android.apps.maps":"com.waze",index==3?"Google Maps":"Waze");
            }).setNegativeButton("Đóng",null).show();
    }
    private void openEmbedded(String pkg){
        if(!HomeMapHost.MAP.equals(pkg)&&getPackageManager().getLaunchIntentForPackage(pkg)==null){missingApp(pkg.equals("com.google.android.youtube")?"YouTube":"YouTube Music",pkg);return;}
        panePackage=pkg;mapHost.selectPackage(pkg);mapHost.focusMap();updateDockSelection();applyMapExpansion();
    }
    private void openMedia(String pkg){
        if(pkg.equals("com.google.android.youtube")||pkg.equals("com.google.android.apps.youtube.music")){chooseMediaLaunch(pkg);return;}
        for(AppEntry entry:apps)if(entry.component.getPackageName().equals(pkg)){launch(entry);return;}
        openSlot(1);
    }
    private void launch(AppEntry app) {
        String selected=app.component.getPackageName();
        if(selected.equals("com.google.android.apps.maps")||selected.equals("com.waze")){openMapPackage(selected,app.label);return;}
        if(selected.equals("com.google.android.youtube")||selected.equals("com.google.android.apps.youtube.music")){chooseMediaLaunch(selected);return;}
        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); }
        catch (RuntimeException error) { Toast.makeText(this, "Không mở được ứng dụng. Bạn hãy chọn lại ứng dụng cho ô này.", Toast.LENGTH_LONG).show(); loadApps(); buildHome(); }
    }
    private void chooseMediaLaunch(String pkg){
        String label=pkg.equals("com.google.android.youtube")?"YouTube":"YouTube Music";
        if(getPackageManager().getLaunchIntentForPackage(pkg)==null){missingApp(label,pkg);return;}
        new AlertDialog.Builder(this).setTitle("Mở "+label).setItems(new String[]{"Trong launcher","Mở ứng dụng riêng"},(dialog,which)->{if(which==0)openEmbedded(pkg);else openMediaExternal(pkg);}).setNegativeButton("Hủy",null).show();
    }
    private void openMediaExternal(String pkg){
        Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);if(intent==null)return;
        // Return the Home pane to navigation before moving the media task to the primary display.
        if(pkg.equals(panePackage)){panePackage=mapPackage();mapHost.selectPackage(panePackage);updateDockSelection();}
        try{android.app.ActivityOptions options=android.app.ActivityOptions.makeBasic().setLaunchDisplayId(0);startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),options.toBundle());}
        catch(RuntimeException error){Toast.makeText(this,"Chưa mở được ứng dụng riêng trên firmware này",Toast.LENGTH_LONG).show();}
    }
    private boolean isDefaultHome() {
        ResolveInfo result = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        return result != null && result.activityInfo != null && getPackageName().equals(result.activityInfo.packageName);
    }
    private void openSettings(String action) {
        try { startActivity(new Intent(action)); }
        catch (RuntimeException error) { Toast.makeText(this, "Mở Cài đặt Android > Ứng dụng mặc định > Ứng dụng màn hình chính > MG Home.", Toast.LENGTH_LONG).show(); }
    }

    private final class AppEntry {
        final String label; final ComponentName component; final ResolveInfo info;
        AppEntry(String label, ComponentName component, ResolveInfo info) { this.label = label; this.component = component; this.info = info; }
        Drawable icon() { return info.loadIcon(getPackageManager()); }
    }
    private final class Panel {
        final Dialog dialog; final LinearLayout body;
        Panel(String title, String description) {
            dialog = new Dialog(HomeActivity.this); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE); body = column(); body.setPadding(dp(28), dp(24), dp(28), dp(22)); body.setBackground(surface(BG, BORDER, 22));
            LinearLayout head = row(); TextView heading = text(title, 24, WHITE); medium(heading); head.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
            TextView close = text("Đóng", 14, MUTED); close.setGravity(Gravity.CENTER); clickable(close, PANEL, BORDER, 12); close.setOnClickListener(v -> dialog.dismiss()); head.addView(close, lp(80, 48)); body.addView(head); space(body, 12);
            TextView caption = text(description, 14, MUTED); body.addView(caption); space(body, 20); dialog.setContentView(body);
            Window window=dialog.getWindow();if(window!=null)window.setWindowAnimations(UiMotion.enabled(HomeActivity.this)?getResources().getIdentifier("PanelMotion","style",getPackageName()):0);
        }
        void show() {
            dialog.show(); Window window = dialog.getWindow(); if (window != null) { window.setBackgroundDrawableResource(android.R.color.transparent); window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); window.setDimAmount(.65f); window.setLayout((int)(getResources().getDisplayMetrics().widthPixels * .86f), (int)(getResources().getDisplayMetrics().heightPixels * .84f)); window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); }
        }
    }

    private void showApps(final Integer slot) {
        loadApps(); Panel panel = new Panel(slot == null ? "Tất cả ứng dụng" : "Ứng dụng cho “" + TITLES[slot] + "”", slot == null ? "Mở nhanh các ứng dụng đã cài trên thiết bị." : "Chọn ứng dụng sẽ mở khi chạm vào ô này.");
        EditText search = new EditText(this); search.setSingleLine(true); search.setTextColor(WHITE); search.setHintTextColor(MUTED); search.setHint("Tìm ứng dụng…"); search.setTextSize(16); search.setPadding(dp(18), 0, dp(18), 0); search.setBackground(surface(PANEL, BORDER, 12)); panel.body.addView(search, lp(-1, 52)); space(panel.body, 16);
        AppAdapter adapter = new AppAdapter(slot == null); final TextView empty = text("Không tìm thấy ứng dụng", 16, MUTED); empty.setGravity(Gravity.CENTER);
        FrameLayout results = new FrameLayout(this); panel.body.addView(results, new LinearLayout.LayoutParams(-1, 0, 1)); results.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        if (slot == null) {
            GridView list = new GridView(this); list.setNumColumns(5); list.setVerticalSpacing(dp(14)); list.setHorizontalSpacing(dp(12)); list.setStretchMode(GridView.STRETCH_COLUMN_WIDTH); list.setAdapter(adapter); list.setEmptyView(empty); list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); list.setOnItemClickListener((parent, view, position, id) -> { AppEntry app = adapter.filtered.get(position); panel.dialog.dismiss(); launch(app); }); results.addView(list, new FrameLayout.LayoutParams(-1, -1));
        } else {
            ListView list = new ListView(this); list.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); list.setDividerHeight(dp(6)); list.setAdapter(adapter); list.setEmptyView(empty); list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); list.setOnItemClickListener((parent, view, position, id) -> { AppEntry app = adapter.filtered.get(position); preferences.edit().putString(SLOT_IDS[slot], app.component.flattenToString()).commit(); panel.dialog.dismiss(); buildHome(); }); results.addView(list, new FrameLayout.LayoutParams(-1, -1));
            space(panel.body, 14); TextView automatic = text("Tự động chọn ứng dụng phù hợp", 14, accent); automatic.setGravity(Gravity.CENTER); clickable(automatic, PANEL, BORDER, 12); automatic.setOnClickListener(v -> { preferences.edit().remove(SLOT_IDS[slot]).commit(); panel.dialog.dismiss(); buildHome(); }); panel.body.addView(automatic, lp(-1, 48));
        }
        search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int start, int count, int after) {} public void onTextChanged(CharSequence s, int start, int before, int count) { adapter.filter(s.toString()); } public void afterTextChanged(Editable value) {} }); panel.show(); panel.body.setFocusableInTouchMode(true); panel.body.requestFocus();
    }

    private final class AppAdapter extends BaseAdapter {
        final List<AppEntry> filtered = new ArrayList<>(apps); final boolean grid;
        AppAdapter(boolean grid) { this.grid = grid; }
        void filter(String query) { String match = normalized(query.trim()); filtered.clear(); for (AppEntry app : apps) if (normalized(app.label).contains(match) || app.component.getPackageName().toLowerCase(Locale.ROOT).contains(match)) filtered.add(app); notifyDataSetChanged(); }
        public int getCount() { return filtered.size(); } public Object getItem(int index) { return filtered.get(index); } public long getItemId(int index) { return index; }
        public View getView(int position, View convertView, ViewGroup parent) {
            AppEntry app = filtered.get(position); LinearLayout item = grid ? column() : row(); item.setPadding(dp(16), dp(12), dp(16), dp(12)); item.setGravity(grid ? Gravity.CENTER : Gravity.CENTER_VERTICAL); item.setBackground(surface(PANEL, BORDER, 14));
            UiMotion.feedback(item,theme,14,.975f);item.setFocusable(false);
            ImageView icon = new ImageView(HomeActivity.this); icon.setImageDrawable(app.icon()); item.addView(icon, lp(grid ? 46 : 40, grid ? 46 : 40));
            if (grid) { space(item, 12); TextView label = text(app.label, 14, WHITE); label.setGravity(Gravity.CENTER); label.setMaxLines(2); label.setEllipsize(TextUtils.TruncateAt.END); item.addView(label, lp(-1, 40)); item.setLayoutParams(new GridView.LayoutParams(-1, dp(126))); }
            else { LinearLayout labels = column(); LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(0, -2, 1); labelsParams.leftMargin = dp(18); item.addView(labels, labelsParams); TextView label = text(app.label, 17, WHITE); medium(label); labels.addView(label); space(labels, 5); TextView pkg = text(app.component.getPackageName(), 12, MUTED); pkg.setSingleLine(true); pkg.setEllipsize(TextUtils.TruncateAt.END); labels.addView(pkg); item.setLayoutParams(new ListView.LayoutParams(-1, dp(78))); }
            item.setContentDescription(app.label); return item;
        }
    }

    private void showSettings() {
        Panel panel = new Panel("Cài đặt", "Cá nhân hóa không gian của bạn."); ScrollView scroll = new ScrollView(this); LinearLayout settings = column(); scroll.addView(settings); panel.body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        settings.addView(settingRow("home", "Màn hình chính mặc định", isDefaultHome() ? "Đang dùng MG Home Preview" : "Chọn MG Home Preview", () -> { panel.dialog.dismiss(); openSettings(Settings.ACTION_HOME_SETTINGS); })); space(settings, 20);
        TextView appearanceLabel = text("GIAO DIỆN", 11, MUTED); appearanceLabel.setLetterSpacing(.12f); settings.addView(appearanceLabel); space(settings, 12);
        LinearLayout appearance = row(); String[] toneNames = {"Sáng", "Tối"};
        for (int i=0; i<2; i++) { final boolean light = i==0; boolean selected = theme.light==light; TextView choice = text((selected ? "✓  " : "") + toneNames[i], 17, selected ? accent : WHITE); choice.setGravity(Gravity.CENTER); clickable(choice, selected ? theme.inset : PANEL, selected ? accent : BORDER, 16); LinearLayout.LayoutParams toneParams = new LinearLayout.LayoutParams(0, dp(58), 1); if (i==0) toneParams.rightMargin=dp(12); appearance.addView(choice,toneParams); choice.setContentDescription("Giao diện " + toneNames[i].toLowerCase(VI)); choice.setOnClickListener(v -> { preferences.edit().putBoolean("light_theme", light).commit(); panel.dialog.dismiss(); buildHome(); }); } settings.addView(appearance); space(settings,22);
        TextView colorLabel = text("MÀU NHẤN", 11, MUTED); colorLabel.setLetterSpacing(.12f); settings.addView(colorLabel); space(settings, 12); LinearLayout colors = row();
        int[] palette = {Color.rgb(222, 61, 72), Color.rgb(73, 173, 204), Color.rgb(184, 146, 98)}; String[] names = {"Đỏ", "Xanh", "Đồng"};
        for (int i = 0; i < palette.length; i++) { final int color = palette[i]; TextView option = text(names[i] + (accent == color ? "  ✓" : ""), 15, color); option.setGravity(Gravity.CENTER); clickable(option, PANEL, accent == color ? color : BORDER, 12); LinearLayout.LayoutParams colorParams = new LinearLayout.LayoutParams(0, dp(48), 1); colorParams.rightMargin = dp(10); colors.addView(option, colorParams); option.setOnClickListener(v -> { accent = color; preferences.edit().putInt("accent", color).commit(); panel.dialog.dismiss(); buildHome(); }); } settings.addView(colors); space(settings, 22);
        boolean reduced=preferences.getBoolean("reduce_motion",false);
        settings.addView(settingRow("settings","Chuyển động giao diện",reduced?"Giảm chuyển động":"Nhẹ nhàng · phản hồi khi chạm",()->{new AlertDialog.Builder(this).setTitle("Chuyển động giao diện").setSingleChoiceItems(new String[]{"Nhẹ nhàng","Giảm chuyển động"},reduced?1:0,(d,n)->{preferences.edit().putBoolean("reduce_motion",n==1).apply();d.dismiss();panel.dialog.dismiss();buildHome();}).setNegativeButton("Đóng",null).show();}));space(settings,8);
        settings.addView(settingRow("maps","Bản đồ trên Home","MapLibre · OpenFreeMap · không cần ADB",()->{panel.dialog.dismiss();showMapInfo();}));space(settings,8);
        settings.addView(settingRow("maps","Giấy phép bản đồ","Nguồn mở và ghi công dữ liệu",()->{panel.dialog.dismiss();showMapLicenses();}));space(settings,8);
        settings.addView(settingRow("maps","Giao diện bản đồ","Theo Home, theo giờ hoặc chọn sáng/tối",()->{panel.dialog.dismiss();mapHost.displayOptions();}));space(settings,8);
        settings.addView(settingRow("maps","Vị trí trên bản đồ",mapHost.status(),()->{panel.dialog.dismiss();openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS);}));space(settings,8);
        settings.addView(settingRow("music", "Điều khiển nhạc và video", "YouTube / YouTube Music qua companion", () -> { panel.dialog.dismiss();new AlertDialog.Builder(this).setTitle("Điều khiển trình phát").setMessage("YouTube và YouTube Music dùng ADB companion để đọc tên bài, ảnh bìa, tiến độ và điều khiển phát. Không cần cấp quyền đọc toàn bộ thông báo cho hai ứng dụng này.\n\nCác trình phát khác có thể dùng quyền truy cập thông báo tùy chọn của Android.").setPositiveButton("Đóng",null).setNeutralButton("Trình phát khác",(d,w)->openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)).show(); })); space(settings, 22);
        settings.addView(settingRow("car", "Nguồn thông tin xe · CAN / OBD", "Tự kết nối CAN TX8 và ELM327 Bluetooth SPP", () -> {panel.dialog.dismiss();new vn.tx8.vehicle.VehiclePanel(this,theme,true).show();}));space(settings,8);
        settings.addView(settingRow("car","Kết nối cảnh báo WYN","Đọc biển báo và tốc độ từ bong bóng WYN",()->{panel.dialog.dismiss();showSpeedWarning();}));space(settings,8);
        boolean warningVisible=preferences.getBoolean("speed_warning_widget",true);
        settings.addView(settingRow("car","Ô cảnh báo tốc độ",warningVisible?"Đang hiển thị · nguồn WYN":"Đang ẩn",()->{new AlertDialog.Builder(this).setTitle("Ô cảnh báo tốc độ").setSingleChoiceItems(new String[]{"Hiển thị trên Home","Ẩn khỏi Home"},warningVisible?0:1,(d,n)->{preferences.edit().putBoolean("speed_warning_widget",n==0).commit();d.dismiss();panel.dialog.dismiss();buildHome();}).setNegativeButton("Đóng",null).show();}));space(settings,8);
        settings.addView(settingRow("music", "Âm lượng đa phương tiện", "Điều chỉnh âm lượng Android", () -> {panel.dialog.dismiss();showVolume();}));space(settings,22);
        TextView shortcutLabel = text("ỨNG DỤNG", 11, MUTED); shortcutLabel.setLetterSpacing(.12f); settings.addView(shortcutLabel); space(settings, 12);
        for (int i = 1; i < SLOT_IDS.length; i++) { final int slot = i; AppEntry app = resolveSlot(slot); settings.addView(settingRow(SLOT_IDS[i], TITLES[i], app == null ? "Chưa chọn ứng dụng" : app.label, () -> { panel.dialog.dismiss(); showApps(slot); })); space(settings, 8); }
        space(settings, 12); settings.addView(settingRow("settings", "Cài đặt Android", "Kết nối, âm thanh và cài đặt hệ thống", () -> { panel.dialog.dismiss(); openSettings(Settings.ACTION_SETTINGS); })); space(settings, 20);
        TextView about = text("MG Home Preview · 0.14.0\nBản đồ MapLibre native · dữ liệu OpenFreeMap / OpenStreetMap. Chưa xác nhận trên TX8 thật. Giao thức CAN đã đối chiếu APK TX8; chờ xác nhận bản tin trên xe.\nBộ xoay xe 360° dùng 36 ảnh CGI theo góc; không phải mesh CAD.", 12, MUTED); about.setLineSpacing(dp(5), 1); settings.addView(about); panel.show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==vn.tx8.map.NativeMapPane.LOCATION_PERMISSION&&mapHost!=null)mapHost.permissionResult();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(mapHost!=null)mapHost.documentResult(request,result,data);}
    @Override public void onLowMemory(){super.onLowMemory();if(mapHost!=null)mapHost.lowMemory();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(mapHost!=null)mapHost.saveState(state);}
    private void showMapInfo(){
        new AlertDialog.Builder(this).setTitle("Bản đồ trên Home")
            .setMessage("MapLibre hiển thị trực tiếp trong APK. Không cần máy tính, ADB, WebView hay ứng dụng Google Maps.\n\nĐã có: bản đồ sáng/tối, GPS theo xe, tìm địa điểm, điểm lưu/gần đây, tính tuyến ô tô, Nhà/Công ty, tuyến thay thế khi có, điểm dừng nhiều chặng và dẫn đường trực quan tiếng Việt.\n\nBản này cần Internet để tìm/tính tuyến và tải vùng mới. Thời gian đến là ước tính, chưa có giao thông trực tiếp. Dẫn đường vẫn hoạt động khi mở nhạc hoặc điện thoại, có thông báo để quay lại hoặc Dừng. GPS kém chính xác sẽ tạm chờ. Đã test máy ảo, chưa kiểm chứng dẫn đường trên TX8 thật.\n\nNguồn: © OpenFreeMap · © OpenMapTiles · © OpenStreetMap contributors. Chạm biểu tượng thông tin trên bản đồ để xem ghi công và liên kết nguồn.")
            .setPositiveButton("Đóng",null).setNeutralButton("Tải lại bản đồ",(d,w)->{openEmbedded(mapPackage());mapHost.connect();}).setNegativeButton("Nguồn tìm/tuyến",(d,w)->mapHost.showServices()).show();
    }
    private void showMapLicenses(){
        StringBuilder notice=new StringBuilder();
        try{for(String file:new String[]{"NOTICE.txt","MapLibre-LICENSE.txt","Gestures-LICENSE.txt","Apache-2.0.txt"}){
            try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(getAssets().open("licenses/"+file),java.nio.charset.StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null)notice.append(line).append('\n');notice.append("\n\n");
            }
        }}catch(java.io.IOException error){notice.append("Xem giấy phép tại maplibre.org và apache.org/licenses/LICENSE-2.0.");}
        ScrollView scroll=new ScrollView(this);TextView content=text(notice.toString(),12,WHITE);content.setPadding(dp(20),dp(12),dp(20),dp(12));scroll.addView(content);
        new AlertDialog.Builder(this).setTitle("Giấy phép bản đồ và thư viện").setView(scroll).setPositiveButton("Đóng",null).show();
    }
    private void showVolume(){
        android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
        Panel panel=new Panel("Âm lượng đa phương tiện","Áp dụng cho nhạc, video và âm thanh dẫn đường dùng luồng media của Android.");
        android.widget.SeekBar bar=new android.widget.SeekBar(this);bar.setMax(audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));bar.setProgress(audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));bar.setContentDescription("Âm lượng đa phương tiện");
        TextView value=text(bar.getProgress()+" / "+bar.getMax(),24,WHITE);panel.body.addView(value);space(panel.body,20);panel.body.addView(bar,lp(-1,64));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(android.widget.SeekBar b){}public void onStopTrackingTouch(android.widget.SeekBar b){}public void onProgressChanged(android.widget.SeekBar b,int n,boolean user){if(user)audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,n,0);value.setText(n+" / "+b.getMax());}});panel.show();
    }
    private void showVehicleInfo(){openVehicleInspector(-1);}
    private void openVehicleInspector(int tire){
        if(vehicleInspector!=null&&vehicleInspector.isShowing())return;
        if(mediaPanel!=null)mediaPanel.stop();if(vehicleSummary!=null)vehicleSummary.stop();
        VehicleInspector inspector=new VehicleInspector(this,theme,tire);
        vehicleInspector=inspector;
        inspector.setOnDismissListener(dialog->{if(vehicleInspector==inspector)vehicleInspector=null;if(homeVisible){if(mediaPanel!=null)mediaPanel.start();if(vehicleSummary!=null)vehicleSummary.start();}});
        inspector.show();
    }
    private void showSpeedWarning(){
        new vn.tx8.wyn.WynPanel(this,theme).show();
    }
    private View settingRow(String icon, String title, String detail, Runnable action) {
        LinearLayout item = row(); item.setPadding(dp(18), dp(12), dp(18), dp(12)); clickable(item, PANEL, BORDER, 14); item.addView(new IconView(icon, accent), lp(28, 28)); LinearLayout labels = column(); LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1); labelParams.leftMargin = dp(18); item.addView(labels, labelParams);
        TextView heading = text(title, 17, WHITE); medium(heading); labels.addView(heading); space(labels, 6); labels.addView(text(detail, 13, MUTED)); item.addView(new IconView("arrow", MUTED), lp(18, 18)); item.setOnClickListener(v -> action.run()); item.setContentDescription(title + ". " + detail); return item;
    }

    private final class RoadArt extends View {
        final Paint paint = new Paint(3); RoadArt() { super(HomeActivity.this); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); float w = getWidth(), h = getHeight(); paint.setStyle(Paint.Style.FILL); paint.setShader(new LinearGradient(0, 0, w, h, Color.rgb(26, 40, 52), Color.rgb(14, 24, 33), Shader.TileMode.CLAMP)); canvas.drawRect(0, 0, w, h, paint); paint.setShader(null);
            canvas.save(); canvas.translate(w * .50f, h * .69f); canvas.rotate(-28); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2));
            for (int i = 0; i < 5; i++) { paint.setColor(Color.argb(10 + i * 3, Color.red(accent), Color.green(accent), Color.blue(accent))); Path road = new Path(); road.moveTo(-w, h * .2f + i * dp(24)); road.cubicTo(-w * .4f, -h * .05f + i * dp(24), w * .1f, h * .4f + i * dp(24), w, h * .12f + i * dp(24)); canvas.drawPath(road, paint); }
            canvas.restore(); paint.setStyle(Paint.Style.FILL);
        }
    }
    private final class IconView extends View {
        final String type; int color; final Paint paint = new Paint(3);
        void tint(int value){if(color!=value){color=value;invalidate();}}
        IconView(String type, int color) { super(HomeActivity.this); this.type = type; this.color = color; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        private void line(Canvas c, float a, float b, float d, float e) { c.drawLine(a, b, d, e, paint); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); c.save(); c.scale(getWidth()/64f, getHeight()/64f); paint.setColor(color); paint.setStrokeWidth(3.5f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); paint.setStyle(Paint.Style.STROKE); Path p = new Path();
            switch (type) {
                case "maps": p.moveTo(32, 7); p.lineTo(52, 54); p.lineTo(32, 43); p.lineTo(12, 54); p.close(); c.drawPath(p, paint); line(c, 32, 8, 32, 43); break;
                case "waze": c.drawRoundRect(new RectF(8, 13, 56, 49), 16, 16, paint); line(c, 17, 45, 12, 55); c.drawCircle(23, 30, 2, paint); c.drawCircle(42, 30, 2, paint); c.drawArc(new RectF(22, 26, 42, 42), 20, 140, false, paint); break;
                case "music": line(c, 26, 47, 26, 16); line(c, 26, 16, 51, 10); line(c, 51, 10, 51, 41); line(c, 26, 25, 51, 19); c.drawOval(new RectF(10, 42, 26, 54), paint); c.drawOval(new RectF(35, 36, 51, 48), paint); break;
                case "phone": p.moveTo(15, 9); p.lineTo(25, 21); p.lineTo(19, 28); p.cubicTo(22, 36, 28, 42, 36, 45); p.lineTo(43, 39); p.lineTo(55, 49); p.cubicTo(52, 60, 42, 58, 31, 51); p.cubicTo(18, 43, 5, 26, 8, 15); p.close(); c.drawPath(p, paint); break;
                case "youtube": c.drawRoundRect(new RectF(6,16,58,49),10,10,paint);p.moveTo(27,25);p.lineTo(41,32);p.lineTo(27,40);p.close();c.drawPath(p,paint);break;
                case "car":c.drawRoundRect(new RectF(8,28,56,47),5,5,paint);p.moveTo(14,28);p.lineTo(21,16);p.lineTo(44,16);p.lineTo(51,28);c.drawPath(p,paint);c.drawCircle(18,49,5,paint);c.drawCircle(47,49,5,paint);break;
                case "carlink": c.drawRoundRect(new RectF(12, 6, 39, 57), 5, 5, paint); line(c, 22, 12, 29, 12); line(c, 23, 50, 28, 50); p.moveTo(43, 23); p.cubicTo(55, 23, 55, 39, 45, 39); p.moveTo(42, 30); p.cubicTo(32, 30, 32, 45, 44, 45); c.drawPath(p, paint); break;
                case "radio": c.drawRoundRect(new RectF(7, 22, 57, 53), 5, 5, paint); line(c, 14, 21, 47, 9); c.drawCircle(43, 37, 9, paint); line(c, 15, 31, 25, 31); line(c, 15, 38, 25, 38); line(c, 15, 45, 21, 45); break;
                case "apps": for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) c.drawRoundRect(new RectF(10 + x * 17, 10 + y * 17, 20 + x * 17, 20 + y * 17), 2, 2, paint); break;
                case "home": p.moveTo(8, 29); p.lineTo(32, 9); p.lineTo(56, 29); p.moveTo(15, 25); p.lineTo(15, 54); p.lineTo(49, 54); p.lineTo(49, 25); p.moveTo(26, 54); p.lineTo(26, 37); p.lineTo(38, 37); p.lineTo(38, 54); c.drawPath(p, paint); break;
                case "settings": c.drawCircle(32, 32, 18, paint); c.drawCircle(32, 32, 7, paint); for (int i = 0; i < 8; i++) { c.save(); c.rotate(i * 45, 32, 32); line(c, 32, 7, 32, 13); c.restore(); } break;
                default: line(c, 17, 47, 47, 17); line(c, 23, 17, 47, 17); line(c, 47, 17, 47, 41); break;
            }
            c.restore();
        }
    }
}
