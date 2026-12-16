package vn.tx8.map;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import vn.tx8.map.core.NavPoint;
import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.location.LocationComponent;
import org.maplibre.android.location.LocationComponentActivationOptions;
import org.maplibre.android.location.modes.RenderMode;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.BackgroundLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import static org.maplibre.android.style.layers.PropertyFactory.*;

/** Native renderer. No bridge, secondary app, WebView or Google Play Services required. */
public final class NativeMapPane extends FrameLayout implements LocationListener {
    public static final int LOCATION_PERMISSION = 381;
    private static final LatLng DEFAULT_CENTER = new LatLng(10.7769, 106.7009);
    private static final float DEFAULT_ZOOM = 12f;
    private final Activity activity;
    private final SharedPreferences prefs;
    private final LocationManager locations;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MapView view;
    private final TextView status, locate, orientation, overview, destination, attribution;
    private final VehicleCourse vehicleCourse = new VehicleCourse();
    private final OfflineMaps offlineMaps;
    private final LinearLayout controls;
    private MapLibreMap map;
    private Location fix;
    private Marker pin;
    private LatLng pinnedPoint;
    private boolean started, resumed, destroyed, listening, styleReady, mapFailed, following;
    private boolean light;
    private int styleGeneration;
    private String styleUrl;
    private JourneyPanel journey;
    private final NavigationService.Listener navigationListener = state -> {
        if(!resumed||destroyed)return;
        journey.syncNavigation(state);
        if (state != null && state.running) {
            stopLocations();
            Location latest = state.location();
            if (latest != null) onLocationChanged(latest);
            restoreJourneyPin(state.destination);
        } else startLocations();
    };
    private final Runnable styleTimeout = () -> {
        if (!destroyed && !styleReady) { mapFailed = true; updateStatus(); }
    };
    private final Runnable freshness = new Runnable() {
        @Override public void run() {
            if (!resumed || destroyed) return;
            if (fix != null && !fresh(fix)) {
                fix = null;
                if (map != null && map.getLocationComponent().isLocationComponentActivated())
                    map.getLocationComponent().setLocationComponentEnabled(false);
            }
            boolean requested=resolveTheme(activity.getSharedPreferences("tx8_home",0).getBoolean("light_theme",true));
            if(requested!=light&&MapNetwork.online(activity))applyTheme(requested);
            journey.refreshTraffic();
            updateStatus(); updateDestination(); handler.postDelayed(this, 5000);
        }
    };

    public NativeMapPane(Activity activity) {
        super(activity); this.activity = activity;
        prefs = activity.getSharedPreferences("tx8_map", Context.MODE_PRIVATE);
        locations = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
        following = prefs.getBoolean("follow", true);
        light = resolveTheme(activity.getSharedPreferences("tx8_home", 0).getBoolean("light_theme", true));
        MapLibre.getInstance(activity.getApplicationContext());
        MapNetwork.install(activity);
        offlineMaps = new OfflineMaps(activity, this);
        view = new MapView(activity, new MapLibreMapOptions().textureMode(true).attributionEnabled(true));
        view.setContentDescription("Bản đồ. Kéo để di chuyển, chụm để thu phóng, nhấn giữ để ghim điểm");
        view.onCreate(null); addView(view, new LayoutParams(-1, -1));
        attribution = label("OpenFreeMap · © OpenMapTiles · © OpenStreetMap", 10);
        attribution.setPadding(dp(6), dp(3), dp(6), dp(3));
        LayoutParams credits = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        credits.setMargins(dp(28), 0, dp(8), dp(5));
        addView(attribution, credits);
        status = label("Đang tải bản đồ…", 12);
        status.setPadding(dp(12), dp(9), dp(12), dp(9));
        LayoutParams badge = new LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
        badge.setMargins(dp(12), dp(12), dp(72), 0); addView(status, badge);
        status.setOnClickListener(v -> { if (mapFailed) retry(); else locate(); });

        controls = new LinearLayout(activity); controls.setOrientation(LinearLayout.VERTICAL);
        LayoutParams controlSize = new LayoutParams(dp(48), -2, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        controlSize.setMargins(0, dp(40), dp(12), dp(24)); addView(controls, controlSize);
        locate = button("◎", "Về vị trí hiện tại", () -> locate());
        button("+", "Phóng to bản đồ", () -> zoom(1));
        button("−", "Thu nhỏ bản đồ", () -> zoom(-1));
        orientation = button("↑", "Chuyển hướng Bắc hoặc hướng xe", this::toggleOrientation);
        updateOrientationControl();
        overview = button("▣", "Xem toàn tuyến", () -> journey.overview());
        overview.setVisibility(GONE);
        destination = label("", 12); destination.setPadding(dp(12), dp(8), dp(12), dp(8));
        destination.setVisibility(GONE);
        LayoutParams pinSize = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        pinSize.setMargins(dp(12), 0, dp(76), dp(32)); addView(destination, pinSize);
        removeView(destination);
        journey = new JourneyPanel(activity, this, destination);
        addView(journey, new LayoutParams(-1,-1));
        view.addOnDidFailLoadingMapListener(error -> {
            if (destroyed) return;
            mapFailed = true; updateStatus();
            android.util.Log.w("MGMap", "Map resource unavailable: " + error);
        });
        view.getMapAsync(ready -> {
            if (destroyed) return;
            map = ready;
            map.getUiSettings().setLogoEnabled(false);
            map.getUiSettings().setCompassEnabled(false);
            map.getUiSettings().setAttributionEnabled(true);
            map.getUiSettings().setAttributionGravity(Gravity.BOTTOM | Gravity.LEFT);
            map.getUiSettings().setAttributionMargins(dp(8), 0, 0, dp(4));
            map.setMinZoomPreference(2); map.setMaxZoomPreference(19);
            map.moveCamera(CameraUpdateFactory.newCameraPosition(pinnedPoint==null?restoredCamera():new CameraPosition.Builder().target(pinnedPoint).zoom(16).build()));
            map.addOnCameraMoveStartedListener(reason -> {
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    following = false; prefs.edit().putBoolean("follow", false).apply(); updateStatus();
                }
            });
            map.addOnCameraIdleListener(() -> saveCamera());
            map.addOnMapLongClickListener(point -> { setPin(point); return true; });
            loadStyle();
        });
        applyTheme(light);
    }

    private boolean courseUp() { return prefs.getBoolean("course_up", true); }

    private void updateOrientationControl() {
        orientation.setText(courseUp() ? "↑" : "N");
    }

    private void toggleOrientation() {
        boolean course = !courseUp();
        prefs.edit().putBoolean("course_up", course).apply();
        updateOrientationControl();
        if (map != null) {
            if (!course) map.resetNorth();
            else if (following) centerOnFix(false);
            else if (Float.isFinite(vehicleCourse.bearing()))
                map.easeCamera(CameraUpdateFactory.bearingTo(vehicleCourse.bearing()), 700);
        }
        android.widget.Toast.makeText(activity, course ? "Theo hướng xe" : "Cố định hướng Bắc", android.widget.Toast.LENGTH_SHORT).show();
    }

    private CameraPosition restoredCamera() {
        double lat = Double.longBitsToDouble(prefs.getLong("latitude", Double.doubleToLongBits(DEFAULT_CENTER.getLatitude())));
        double lon = Double.longBitsToDouble(prefs.getLong("longitude", Double.doubleToLongBits(DEFAULT_CENTER.getLongitude())));
        float zoom = prefs.getFloat("zoom", DEFAULT_ZOOM), bearing = prefs.getFloat("bearing", 0), tilt = prefs.getFloat("tilt", 0);
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 85 || Math.abs(lon) > 180)
            { lat = DEFAULT_CENTER.getLatitude(); lon = DEFAULT_CENTER.getLongitude(); }
        return new CameraPosition.Builder().target(new LatLng(lat, lon))
                .zoom(Float.isFinite(zoom) ? Math.max(2, Math.min(19, zoom)) : DEFAULT_ZOOM)
                .bearing(Float.isFinite(bearing) ? bearing : 0)
                .tilt(Float.isFinite(tilt) ? Math.max(0, Math.min(60, tilt)) : 0).build();
    }
    private void saveCamera() {
        if (map == null || destroyed) return;
        CameraPosition c = map.getCameraPosition(); if (c.target == null) return;
        prefs.edit().putLong("latitude", Double.doubleToLongBits(c.target.getLatitude()))
                .putLong("longitude", Double.doubleToLongBits(c.target.getLongitude()))
                .putFloat("zoom", (float)c.zoom).putFloat("bearing", (float)c.bearing).putFloat("tilt", (float)c.tilt).apply();
    }
    private void loadStyle() {
        if (map == null || destroyed) return;
        final int generation = ++styleGeneration;
        styleReady = false; mapFailed = false;
        styleUrl = basemapStyle(light);
        updateStatus(); handler.removeCallbacks(styleTimeout); handler.postDelayed(styleTimeout, 20000);
        map.setStyle(styleUrl, style -> {
            if (destroyed || generation != styleGeneration) return;
            if (!light) improveNightContrast(style);
            styleReady = true; mapFailed = false; handler.removeCallbacks(styleTimeout);
            if(pinnedPoint!=null&&pin==null)pin=map.addMarker(new MarkerOptions().position(pinnedPoint));
            updateLocationLayer(); updateStatus(); journey.onStyleLoaded();
        });
    }
    String basemapStyle(boolean light) { return "https://tiles.openfreemap.org/styles/"+(light?"liberty":"dark"); }
    boolean isLightMap() { return light; }
    void refreshMapAttribution(){
        String text="OpenFreeMap · © OpenMapTiles · © OpenStreetMap"+(journey.trafficVisible()?" · © TomTom":"");
        if(!text.contentEquals(attribution.getText()))attribution.setText(text);
    }
    void showOfflineMaps(vn.tx8.map.core.RoutePlan route){offlineMaps.show(route);}
    void openOfflineArea(LatLngBounds area,boolean light,double maxZoom){
        prefs.edit().putString("map_theme",light?"light":"dark").apply();
        applyTheme(light);follow(false);
        if(map!=null)map.easeCamera(CameraUpdateFactory.newLatLngZoom(area.getCenter(),Math.min(maxZoom,12)),600);
    }
    public void retry() { loadStyle(); }
    private void improveNightContrast(Style style) {
        // Keep the provider's data, filters, widths and zoom rules; adapt only the palette.
        for (Layer layer : style.getLayers()) {
            String id = layer.getId();
            if (layer instanceof BackgroundLayer) layer.setProperties(backgroundColor(0xff17242d));
            else if (layer instanceof SymbolLayer) layer.setProperties(textColor(0xffb7c8d6), textHaloColor(0xff17242d), textHaloWidth(1f));
            else if (layer instanceof LineLayer) {
                if (id.startsWith("highway")) layer.setProperties(lineColor(id.contains("casing") ? 0xff273a47
                        : id.contains("motorway") ? 0xff9b9f83 : id.contains("major") ? 0xff6d8291 : 0xff465e70));
                else if (id.equals("waterway")) layer.setProperties(lineColor(0xff23495f));
                else if (id.startsWith("boundary")) layer.setProperties(lineColor(0xff68808f));
            } else if (layer instanceof FillLayer) {
                if (id.equals("water")) layer.setProperties(fillColor(0xff15384c));
                else if (id.equals("building")) layer.setProperties(fillColor(0xff1d303d), fillOutlineColor(0xff2b414f));
                else if (id.contains("park") || id.contains("wood")) layer.setProperties(fillColor(0xff234039));
                else if (id.contains("residential")) layer.setProperties(fillColor(0xff1d2c36));
            }
        }
    }
    private boolean resolveTheme(boolean home){
        String mode=prefs.getString("map_theme","home");if(mode.equals("light"))return true;if(mode.equals("dark"))return false;
        if(mode.equals("auto")){int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);return hour>=6&&hour<18;}return home;
    }
    public void displayOptions(){
        String[] modes={"home","auto","light","dark"};String value=prefs.getString("map_theme","home");int checked=0;for(int i=0;i<modes.length;i++)if(modes[i].equals(value))checked=i;
        new AlertDialog.Builder(activity).setTitle("Giao diện bản đồ").setSingleChoiceItems(new String[]{"Theo giao diện Home","Theo giờ · Sáng 06:00–18:00","Luôn sáng","Luôn tối"},checked,(dialog,i)->{
            prefs.edit().putString("map_theme",modes[i]).apply();applyTheme(activity.getSharedPreferences("tx8_home",0).getBoolean("light_theme",true));dialog.dismiss();
        }).setNegativeButton("Đóng",null).show();
    }
    public void applyTheme(boolean value) {
        value=resolveTheme(value);boolean changed = light != value; light = value;
        setBackgroundColor(light ? 0xffe9eef0 : 0xff17242c);
        int fg = light ? 0xff202e39 : 0xffe6eff5;
        status.setTextColor(fg); destination.setTextColor(fg);
        status.setBackground(background()); destination.setBackground(background());
        attribution.setTextColor(fg); attribution.setBackground(background());
        for (int i = 0; i < controls.getChildCount(); i++) {
            TextView b = (TextView)controls.getChildAt(i); b.setTextColor(fg); b.setBackground(background());
        }
        if (map != null) { map.getUiSettings().setAttributionTintColor(fg); if (changed) loadStyle(); }
        if (journey != null) journey.applyTheme(light);
    }
    public void start() { if (!started && !destroyed) { started = true; view.onStart(); } }
    public void resume() {
        if (resumed || destroyed) return;
        start(); resumed = true; view.onResume(); journey.resume(); NavigationService.observe(navigationListener);startLocations(); handler.post(freshness);
    }
    public void pause() {
        if (!resumed || destroyed) return;
        NavigationService.unobserve(navigationListener);journey.pause();offlineMaps.pause();saveCamera();stopLocations();handler.removeCallbacks(freshness);view.onPause();resumed=false;
    }
    public void stop() { pause(); if (started && !destroyed) { view.onStop(); started = false; } }
    public void destroy() { if (destroyed) return; stop(); journey.destroy();offlineMaps.destroy();handler.removeCallbacksAndMessages(null); view.onDestroy(); destroyed = true; }
    public void lowMemory() { if (!destroyed) view.onLowMemory(); }
    public void saveState(Bundle state) { if (!destroyed) { saveCamera(); view.onSaveInstanceState(state); } }
    public String status() { return status.getText().toString(); }

    private boolean permission() {
        return activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean enabled() {
        return locations != null && (locations.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
    }
    private void locate() {
        if (!permission()) {
            if (prefs.getBoolean("asked_location", false)
                    && !activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                    && !activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                new AlertDialog.Builder(activity).setTitle("Cho phép dùng vị trí")
                        .setMessage("Mở Quyền > Vị trí và cho phép MG Home truy cập để định vị xe trên bản đồ.")
                        .setPositiveButton("Mở cài đặt", (d, w) -> activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:" + activity.getPackageName()))))
                        .setNegativeButton("Đóng", null).show(); return;
            }
            prefs.edit().putBoolean("asked_location", true).apply();
            activity.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION);
            return;
        }
        if (!enabled()) {
            new AlertDialog.Builder(activity).setTitle("Bật vị trí trên màn hình")
                    .setMessage("Bản đồ cần GPS của Android để hiển thị vị trí xe.")
                    .setPositiveButton("Mở cài đặt vị trí", (d, w) -> activity.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Đóng", null).show(); return;
        }
        following = true; prefs.edit().putBoolean("follow", true).apply(); startLocations();
        if (fix != null && fresh(fix)) centerOnFix(true); updateStatus();
    }
    public void permissionResult() { if (permission()) locate(); else updateStatus(); }
    private void startLocations() {
        if (!resumed || NavigationService.running() || !permission() || listening || locations == null) { updateStatus(); return; }
        try {
            for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                if (!locations.getAllProviders().contains(provider)) continue;
                locations.requestLocationUpdates(provider, 1000, 0, this, Looper.getMainLooper());
                Location cached = locations.getLastKnownLocation(provider);
                if (cached != null) onLocationChanged(cached);
            }
            listening = true;
        } catch (SecurityException | IllegalArgumentException error) { stopLocations(); }
        updateStatus();
    }
    private void stopLocations() {
        if (locations != null) locations.removeUpdates(this); listening = false;
    }
    private boolean fresh(Location location) {
        long age = (SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos()) / 1000000;
        return Double.isFinite(location.getLatitude()) && Double.isFinite(location.getLongitude())
                && Math.abs(location.getLatitude()) <= 90 && Math.abs(location.getLongitude()) <= 180
                && location.getElapsedRealtimeNanos() > 0 && age >= 0 && age <= 120000
                && location.hasAccuracy() && location.getAccuracy() > 0 && location.getAccuracy() <= 5000;
    }
    @Override public void onLocationChanged(Location location) {
        if (!resumed || destroyed || !fresh(location)) return;
        if (fix != null && fix.getElapsedRealtimeNanos() > location.getElapsedRealtimeNanos()) return;
        if(fix!=null && fresh(fix) && (SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos())<5000000000L
                && location.getAccuracy()>Math.max(50,fix.getAccuracy()*3))return;
        boolean first = fix == null; fix = new Location(location);
        vehicleCourse.update(fix);
        updateLocationLayer(); if (following) centerOnFix(first); updateStatus(); updateDestination(); journey.onLocation(fix);
    }
    private void updateLocationLayer() {
        if (!styleReady || map == null || !permission()) return;
        LocationComponent lc = map.getLocationComponent();
        if (!lc.isLocationComponentActivated()) lc.activateLocationComponent(
                LocationComponentActivationOptions.builder(activity, map.getStyle()).useDefaultLocationEngine(false).build());
        boolean valid = fix != null && fresh(fix);
        lc.setLocationComponentEnabled(valid);
        if (valid) {
            float bearing = vehicleCourse.bearing();
            int mode = Float.isFinite(bearing) ? RenderMode.GPS : RenderMode.NORMAL;
            if (lc.getRenderMode() != mode) lc.setRenderMode(mode);
            Location display = new Location(fix);
            if (mode == RenderMode.GPS) display.setBearing(bearing);
            lc.forceLocationUpdate(display);
        }
    }
    private void centerOnFix(boolean zoomIn) {
        if (map == null || fix == null || !fresh(fix)) return;
        if(journey.navigating() && navigationFix()==null)return;
        CameraPosition current = map.getCameraPosition();
        CameraPosition.Builder camera = new CameraPosition.Builder(current)
                .target(new LatLng(fix.getLatitude(), fix.getLongitude()))
                .zoom(zoomIn ? Math.max(15, current.zoom) : current.zoom);
        float bearing = vehicleCourse.bearing();
        if (!courseUp()) camera.bearing(0);
        else if (Float.isFinite(bearing)) camera.bearing(bearing);
        if (journey.navigating()) {
            double next = journey.nextTurnMeters();
            camera.zoom(next < 150 ? 17.5 : next < 500 ? 16.7 : 15.8).tilt(35);
        }
        map.easeCamera(CameraUpdateFactory.newCameraPosition(camera.build()), 700);
    }
    private void updateStatus() {
        if (destroyed) return;
        String message = mapFailed ? "Không tải được bản đồ · Chạm thử lại" : !styleReady ? "Đang tải bản đồ…"
                : !permission() ? "Bật vị trí để định vị xe" : !enabled() ? "GPS đang tắt · Chạm để bật"
                : fix == null ? "Đang tìm vị trí GPS…"
                : (following ? "Đang theo xe" : "Đang xem bản đồ") + " · ±" + Math.round(fix.getAccuracy()) + " m";
        if(styleReady&&!mapFailed&&!MapNetwork.online(activity))message="Ngoại tuyến · "+message;
        status.setText(message); status.setContentDescription(message);
        locate.setTextColor(following && fix != null ? 0xff2c91c5 : (light ? 0xff202e39 : 0xffe6eff5));
        locate.setSelected(following && fix != null);
    }
    @Override public void onProviderEnabled(String provider) { updateStatus(); }
    @Override public void onProviderDisabled(String provider) {
        if (!enabled()) { fix = null; updateLocationLayer(); updateDestination(); } updateStatus();
    }
    @Override public void onStatusChanged(String provider, int state, Bundle extras) { updateStatus(); }
    private void zoom(int delta) { if (map != null) map.animateCamera(CameraUpdateFactory.zoomBy(delta)); }
    private void setPin(LatLng point) {
        if (destroyed) return;
        if (pin != null && map != null) map.removeMarker(pin);
        pinnedPoint = point; pin = map!=null&&styleReady?map.addMarker(new MarkerOptions().position(point)):null; updateDestination();
        journey.onPin(new NavPoint(point.getLatitude(),point.getLongitude(),"Điểm đã ghim",""));
    }
    private void restoreJourneyPin(NavPoint target){
        if(target==null)return;
        if(pinnedPoint!=null&&Math.abs(pinnedPoint.getLatitude()-target.latitude)<.000001&&Math.abs(pinnedPoint.getLongitude()-target.longitude)<.000001)return;
        if(pin!=null&&map!=null)map.removeMarker(pin);pinnedPoint=new LatLng(target.latitude,target.longitude);
        pin=map!=null&&styleReady?map.addMarker(new MarkerOptions().position(pinnedPoint)):null;updateDestination();
    }
    private String coordinates() { return String.format(Locale.US, "%.5f, %.5f", pinnedPoint.getLatitude(), pinnedPoint.getLongitude()); }
    private void updateDestination() {
        if (pinnedPoint == null) { destination.setVisibility(GONE); if(journey!=null)journey.refresh(); return; }
        String distance = "";
        if (fix != null && fresh(fix)) {
            float[] result = new float[1]; Location.distanceBetween(fix.getLatitude(), fix.getLongitude(), pinnedPoint.getLatitude(), pinnedPoint.getLongitude(), result);
            distance = String.format(new Locale("vi", "VN"), " · %.1f km đường thẳng", result[0] / 1000);
        }
        destination.setText("Điểm ghim · " + coordinates() + distance); destination.setVisibility(VISIBLE); if(journey!=null)journey.refresh();
    }
    void showRouteOverview(boolean available){overview.setVisibility(available?VISIBLE:GONE);}
    MapLibreMap renderer(){return map;}
    NavPoint mapCenter(){LatLng c=map==null?DEFAULT_CENTER:map.getCameraPosition().target;return new NavPoint(c.getLatitude(),c.getLongitude(),"Tâm bản đồ","");}
    Location navigationFix(){
        if(NavigationService.running()){NavigationService.State s=NavigationService.current();Location live=s==null?null:s.location();return NavigationService.precise(live)?live:null;}
        if(fix==null||!fresh(fix)||fix.getAccuracy()>50||!permission()||!enabled())return null;
        long age=(SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos())/1000000;
        return age<=15000?new Location(fix):null;
    }
    void locateForJourney(){locate();}
    void follow(boolean enabled){following=enabled;prefs.edit().putBoolean("follow",enabled).apply();if(enabled)centerOnFix(true);}
    void journeyStatusOffset(int top){LayoutParams size=(LayoutParams)status.getLayoutParams();size.topMargin=dp(top);status.setLayoutParams(size);}
    void pickPlace(NavPoint point){setPin(new LatLng(point.latitude,point.longitude));journey.rename(point.name,point.address);follow(false);if(map!=null)map.easeCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(point.latitude,point.longitude),16),600);}
    void clearJourneyPin(){if(pin!=null&&map!=null)map.removeMarker(pin);pin=null;pinnedPoint=null;journey.clear();updateDestination();}
    public void showServices(){journey.showServices();}
    public void documentResult(int request,int result,Intent data){journey.documentResult(request,result,data);}
    private TextView button(String glyph, String description, Runnable action) {
        TextView button = label(glyph, (glyph.equals("↑") ? 21 : 25)); button.setGravity(Gravity.CENTER);
        button.setContentDescription(description); button.setFocusable(true); button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(48), dp(48)); size.topMargin = dp(6);
        controls.addView(button, size); button.setElevation(dp(2)); return button;
    }
    private TextView label(String value, int size) {
        TextView text = new TextView(activity); text.setText(value); text.setTextSize(size);
        text.setTypeface(Typeface.create("sans-serif-medium", 0)); text.setIncludeFontPadding(false); return text;
    }
    private GradientDrawable background() {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(light ? 0xf5ffffff : 0xf5212f3a);
        bg.setCornerRadius(dp(14)); bg.setStroke(dp(1), light ? 0x18000000 : 0x20ffffff); return bg;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
