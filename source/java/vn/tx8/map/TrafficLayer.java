package vn.tx8.map;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executor;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.RasterLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.RasterSource;
import org.maplibre.android.style.sources.TileSet;

final class TrafficLayer {
    private static final String BASE = "https://api.tomtom.com/maps/orbis/traffic/";
    private static final String FLOW = "mg-traffic-flow", INCIDENTS = "mg-traffic-incidents";
    private final Activity activity;
    private final NativeMapPane host;
    private final SharedPreferences settings;
    private final Executor worker;
    private AlertDialog dialog;
    private Boolean lastOnline;

    TrafficLayer(Activity activity, NativeMapPane host, Executor worker) {
        this.activity = activity;
        this.host = host;
        this.worker = worker;
        settings = settings(activity);
    }

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("tx8_map_traffic", Context.MODE_PRIVATE);
    }

    static String key(Context context) { return settings(context).getString("key", ""); }

    boolean enabled() { return settings.getBoolean("enabled", false) && !key(activity).isEmpty(); }

    boolean visible() { return enabled() && Boolean.TRUE.equals(lastOnline); }

    void refresh() {
        boolean online = MapNetwork.online(activity);
        if (lastOnline == null || lastOnline != online) {
            lastOnline = online;
            apply();
        }
    }

    void apply() {
        MapLibreMap map = host.renderer();
        Style style = map == null ? null : map.getStyle();
        if (style == null || !style.isFullyLoaded()) return;
        for (String id : new String[]{INCIDENTS,FLOW}) {
            if (style.getLayer(id) != null) style.removeLayer(id);
            if (style.getSource(id) != null) style.removeSource(id);
        }
        if (!visible()) return;
        String before = "mg-home-route-outline";
        if (style.getLayer(before) == null) {
            before = null;
            for (Layer layer : style.getLayers()) {
                if (layer instanceof SymbolLayer) { before = layer.getId(); break; }
            }
        }
        add(style,FLOW,"flow",before);
        add(style,INCIDENTS,"incidents",before);
    }

    private void add(Style style, String id, String kind, String before) {
        TileSet tiles = new TileSet("2.2.0", template(kind,host.isLightMap()));
        tiles.setMinZoom(9);
        tiles.setMaxZoom(18);
        tiles.setAttribution("<a href=\"https://www.tomtom.com/\">© TomTom</a>");
        style.addSource(new RasterSource(id,tiles,256));
        RasterLayer layer = new RasterLayer(id,id);
        if (before == null) style.addLayer(layer); else style.addLayerBelow(layer,before);
    }

    static String template(String kind, boolean light) {
        return BASE+kind+"/raster/tile/{z}/{x}/{y}?apiVersion=2&style="+(light?"light":"dark");
    }

    void show() {
        boolean enabled = enabled();
        String status = enabled ? (MapNetwork.online(activity)?"Đang bật":"Đang chờ Internet") : "Đang tắt";
        dialog = new AlertDialog.Builder(activity).setTitle("Giao thông trực tiếp")
                .setMessage(status+" · TomTom Orbis tại Việt Nam.\n\nXanh: lưu thông tốt. Vàng hoặc đỏ: lưu thông chậm. Biểu tượng trên bản đồ biểu thị sự cố hoặc đường đóng. Phóng to để xem.\n\nLớp giao thông cần API key TomTom của bạn. ETA vẫn tính theo tuyến ô tô.\n\n© TomTom. All rights reserved. © OpenStreetMap contributors (ODbL).")
                .setNeutralButton("API key",(d,w)->editKey()).setNegativeButton("Đóng",null)
                .setPositiveButton(enabled?"Tắt":"Bật",(d,w)->{
                    if(key(activity).isEmpty()){editKey();return;}
                    settings.edit().putBoolean("enabled",!enabled).apply();
                    refresh();apply();host.refreshMapAttribution();
                }).show();
    }

    private void editKey() {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(key(activity).isEmpty()?"API key TomTom":"Nhập khóa mới để thay thế");
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        int inset = (int)(24*activity.getResources().getDisplayMetrics().density);
        layout.setPadding(inset,0,inset,0);
        layout.addView(input);
        TextView status = new TextView(activity);
        layout.addView(status);
        TextView credits = new TextView(activity);
        credits.setText("Bản quyền TomTom Orbis");
        credits.setPadding(0,inset/2,0,inset/3);
        credits.setOnClickListener(v->{
            Intent link=new Intent(Intent.ACTION_VIEW,Uri.parse("https://docs.tomtom.com/tomtom-orbis-maps/documentation/copyright"));
            if(link.resolveActivity(activity.getPackageManager())!=null)activity.startActivity(link);
            else credits.setText("© TomTom. All rights reserved. © OpenStreetMap contributors (ODbL).");
        });
        layout.addView(credits);
        AlertDialog editor = new AlertDialog.Builder(activity).setTitle("API key TomTom").setView(layout)
                .setPositiveButton("Kiểm tra và bật",null).setNegativeButton("Đóng",null)
                .setNeutralButton("Xóa khóa",(d,w)->{
                    settings.edit().remove("key").putBoolean("enabled",false).apply();apply();host.refreshMapAttribution();
                }).create();
        dialog = editor;
        editor.setOnShowListener(v->editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            String value=input.getText().toString().trim();
            if(!value.matches("[A-Za-z0-9_-]{16,128}")){input.setError("Kiểm tra lại API key");return;}
            button.setEnabled(false);
            status.setText("Đang kiểm tra quyền truy cập giao thông…");
            worker.execute(()->{
                String error=verify(value);
                activity.runOnUiThread(()->{
                    if(!editor.isShowing())return;
                    button.setEnabled(true);
                    if(error!=null){status.setText(error);return;}
                    settings.edit().putString("key",value).putBoolean("enabled",true).apply();
                    refresh();apply();host.refreshMapAttribution();editor.dismiss();
                });
            });
        }));
        editor.show();
    }

    private static String verify(String key) {
        for(String kind:new String[]{"flow","incidents"}){
            HttpURLConnection connection=null;
            try{
                // Fixed low-zoom tile covering southern Viet Nam, without sharing GPS during setup.
                String url=template(kind,true).replace("{z}","9").replace("{x}","407").replace("{y}","240");
                connection=(HttpURLConnection)new URL(url).openConnection();
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(8000);connection.setReadTimeout(8000);
                connection.setRequestProperty("User-Agent",MapNetwork.AGENT);
                connection.setRequestProperty("TomTom-Api-Key",key);
                int code=connection.getResponseCode();
                if(code==401||code==403)return "Khóa chưa có quyền truy cập cả dữ liệu lưu lượng và sự cố TomTom.";
                if(code==429)return "TomTom đang giới hạn yêu cầu. Thử lại sau.";
                if(code!=200)return "Máy chủ TomTom chưa trả dữ liệu (HTTP "+code+").";
            }catch(IOException error){return "Chưa kết nối được TomTom. Kiểm tra Internet rồi thử lại.";}
            finally{if(connection!=null)connection.disconnect();}
        }
        return null;
    }

    void dismiss() { if(dialog!=null)dialog.dismiss(); }
}
