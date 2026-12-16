package vn.tx8.map;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RoutePlan;
import vn.tx8.map.core.RouteProgress;
import static org.maplibre.android.style.layers.PropertyFactory.*;

/** Native search and trip UI; active guidance is owned by NavigationService. */
public final class JourneyPanel extends FrameLayout implements PoiPanel.Trip {
    private static final String SOURCE="mg-home-route",OUTLINE="mg-home-route-outline",LINE="mg-home-route-line";
    private final Activity activity;
    private final NativeMapPane host;
    private final MapDataClient client;
    private final SharedPreferences saved;
    private final PoiPanel poiPanel;
    private final TrafficLayer traffic;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newFixedThreadPool(2);
    private final TextView search,title,summary,primary,secondary,utilities,more,maneuver;
    private final TextView coordinates;
    private final LinearLayout card;
    private NavPoint selected,manualOrigin;
    private RoutePlan route;
    private List<RoutePlan> alternatives=new ArrayList<>();
    private final List<NavPoint> remainingStops=new ArrayList<>();
    private String assigningShortcut;
    private boolean addingStop,waitingAtStop;private int completedLegs,totalLegs=1;
    private RouteProgress progress;
    private RouteProgress.Reading reading;
    private boolean light,foreground,navigating,arrived,routePending,routeError,destroyed,serviceAttached;
    private int routeGeneration,searchGeneration,offRouteSamples,arrivalSamples;
    private long offRouteSince,lastReroute,lastFixNanos;
    private String errorText="";
    private MapDataClient.Request routeRequest,searchRequest;
    private AlertDialog searchDialog,menuDialog;

    public JourneyPanel(Activity activity,NativeMapPane host,TextView coordinates){
        super(activity);this.activity=activity;this.host=host;this.coordinates=coordinates;
        client=new MapDataClient(activity);saved=activity.getSharedPreferences("tx8_map_places",0);poiPanel=new PoiPanel(activity,host,this);
        traffic=new TrafficLayer(activity,host,worker);
        search=label("⌕   Tìm địa điểm hoặc địa chỉ",14);search.setGravity(Gravity.CENTER_VERTICAL);search.setPadding(dp(16),0,dp(12),0);
        search.setContentDescription("Tìm địa điểm trên bản đồ");search.setOnClickListener(v->openSearch());
        LayoutParams searchSize=new LayoutParams(-1,dp(48),Gravity.TOP|Gravity.LEFT);searchSize.setMargins(dp(12),dp(12),dp(76),0);addView(search,searchSize);
        maneuver=label("",16);maneuver.setGravity(Gravity.CENTER_VERTICAL);maneuver.setPadding(dp(14),dp(8),dp(14),dp(8));maneuver.setMaxLines(3);maneuver.setEllipsize(TextUtils.TruncateAt.END);maneuver.setVisibility(GONE);maneuver.setOnClickListener(v->showSteps());
        LayoutParams maneuverSize=new LayoutParams(-1,dp(80),Gravity.TOP|Gravity.LEFT);maneuverSize.setMargins(dp(12),dp(12),dp(76),0);addView(maneuver,maneuverSize);
        card=new LinearLayout(activity);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(12),dp(10),dp(12),dp(6));card.setVisibility(GONE);
        LayoutParams cardSize=new LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.LEFT);cardSize.setMargins(dp(12),0,dp(76),dp(32));addView(card,cardSize);
        title=label("",14);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);card.addView(title);
        coordinates.setTextSize(11);coordinates.setPadding(0,dp(4),0,dp(2));coordinates.setBackground(null);card.addView(coordinates);
        summary=label("",12);summary.setPadding(0,dp(5),0,dp(2));summary.setMaxLines(2);card.addView(summary);
        LinearLayout actions=new LinearLayout(activity);actions.setGravity(Gravity.CENTER_VERTICAL);card.addView(actions);
        primary=action(actions,"Đường đi",()->primaryAction(),1.25f);secondary=action(actions,"Lưu điểm",()->{if(route==null)toggleSave();else if(!navigating&&alternatives.size()>1)showAlternatives();else showSteps();},1);
        utilities=action(actions,"Tiện ích",()->poiPanel.open(),.8f);
        more=action(actions,"⋯",()->showPlaceMenu(),.4f);more.setContentDescription("Tùy chọn điểm đến và nguồn bản đồ");
        applyTheme(activity.getSharedPreferences("tx8_home",0).getBoolean("light_theme",true));
    }
    public boolean navigating(){return navigating;}
    public void resume(){poiPanel.resume();foreground=true;syncNavigation(NavigationService.current());refresh();}
    public void pause(){poiPanel.pause();traffic.dismiss();foreground=false;cancelSearch();cancelRoute();if(searchDialog!=null)searchDialog.dismiss();if(menuDialog!=null)menuDialog.dismiss();}
    public void destroy(){pause();poiPanel.destroy();destroyed=true;worker.shutdownNow();handler.removeCallbacksAndMessages(null);}
    public void onPin(NavPoint point){stopNavigation();cancelRoute();alternatives.clear();remainingStops.clear();waitingAtStop=false;completedLegs=0;totalLegs=1;navigating=false;arrived=false;route=null;progress=null;reading=null;routeError=false;errorText="";selected=point;drawRoute();refresh();}
    public void rename(String name,String address){if(selected!=null){selected=new NavPoint(selected.latitude,selected.longitude,name,address);refresh();}}
    public void clear(){stopNavigation();cancelRoute();selected=null;manualOrigin=null;route=null;alternatives.clear();remainingStops.clear();waitingAtStop=false;completedLegs=0;totalLegs=1;progress=null;reading=null;navigating=false;arrived=false;drawRoute();refresh();}
    private void cancelSearch(){searchGeneration++;if(searchRequest!=null)searchRequest.cancel();searchRequest=null;}
    private void cancelRoute(){routeGeneration++;if(routeRequest!=null)routeRequest.cancel();routeRequest=null;routePending=false;}
    public void onStyleLoaded(){drawRoute();poiPanel.styleLoaded();traffic.refresh();traffic.apply();host.refreshMapAttribution();}
    boolean trafficVisible(){return traffic.visible();}
    void refreshTraffic(){traffic.refresh();host.refreshMapAttribution();}

    public void openSearch(){
        if(destroyed)return;
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(20),dp(8),dp(20),dp(8));
        LinearLayout entry=new LinearLayout(activity);entry.setGravity(Gravity.CENTER_VERTICAL);body.addView(entry);
        EditText input=new EditText(activity);input.setSingleLine();input.setTextSize(16);input.setHint("Địa chỉ, địa điểm hoặc vĩ độ, kinh độ");input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);input.setTextColor(foregroundColor());input.setHintTextColor(secondaryColor());
        entry.addView(input,new LinearLayout.LayoutParams(0,dp(52),1));TextView submit=label("Tìm",15);submit.setGravity(Gravity.CENTER);submit.setTextColor(0xff299ac5);entry.addView(submit,new LinearLayout.LayoutParams(dp(64),dp(52)));
        TextView state=label("Điểm đã lưu và điểm đến gần đây",12);state.setPadding(0,dp(12),0,dp(8));body.addView(state);
        ScrollView scroll=new ScrollView(activity);LinearLayout results=new LinearLayout(activity);results.setOrientation(LinearLayout.VERTICAL);scroll.addView(results);body.addView(scroll,new LinearLayout.LayoutParams(-1,dp(228)));
        showResults(results,localPlaces());
        LinearLayout shortcuts=new LinearLayout(activity);shortcuts.setGravity(Gravity.CENTER_VERTICAL);body.addView(shortcuts,1);
        for(String key:new String[]{"home","work"}){
            List<NavPoint> values=readPlaces(key);String label=key.equals("home")?"Nhà":"Công ty";
            action(shortcuts,(values.isEmpty()?"+ ":"⌂ ")+label,()->{
                if(values.isEmpty()){assigningShortcut=key;addingStop=false;state.setText("Chọn địa chỉ "+label+" bằng tìm kiếm hoặc nhập tọa độ");input.requestFocus();}
                else {addingStop=false;choose(values.get(0));if(searchDialog!=null)searchDialog.dismiss();requestRoute(false);}
            },1);
        }
        action(shortcuts,"Tiện ích",()->{if(searchDialog!=null)searchDialog.dismiss();poiPanel.open();},1);
        action(shortcuts,"Điểm lưu",()->{if(searchDialog!=null)searchDialog.dismiss();managePlaces();},1);
        searchDialog=new AlertDialog.Builder(activity).setTitle("Bạn muốn đi đâu?").setView(body).setNegativeButton("Đóng",null).setNeutralButton("Nguồn bản đồ",(d,w)->showServices()).create();
        final AlertDialog dialog=searchDialog;
        Runnable run=()->{
            String query=input.getText().toString().trim();if(query.isEmpty()){state.setText("Điểm đã lưu và điểm đến gần đây");showResults(results,localPlaces());return;}
            NavPoint coordinate=NavPoint.parse(query);if(coordinate!=null){choose(coordinate);dialog.dismiss();return;}
            if(query.length()<2||query.length()>150){state.setText("Nhập từ 2 đến 150 ký tự");return;}
            cancelSearch();final int generation=searchGeneration;final MapDataClient.Request request=new MapDataClient.Request();searchRequest=request;
            NavPoint center=host.mapCenter();state.setText("Đang tìm địa điểm…");submit.setEnabled(false);
            worker.execute(()->{try{List<NavPoint> places=client.search(query,center,request);handler.post(()->{
                if(destroyed||!foreground||request.cancelled()||generation!=searchGeneration||!dialog.isShowing())return;
                submit.setEnabled(true);state.setText(places.isEmpty()?"Không có kết quả. Thử thêm tên quận hoặc thành phố.":"Chọn điểm đến · Photon / © OpenStreetMap");showResults(results,places);
            });}catch(Exception error){handler.post(()->{if(!destroyed&&foreground&&!request.cancelled()&&generation==searchGeneration&&dialog.isShowing()){submit.setEnabled(true);state.setText(networkError(error));}});}});
        };
        submit.setOnClickListener(v->run.run());input.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_SEARCH){run.run();return true;}return false;});
        dialog.setOnDismissListener(d->{cancelSearch();assigningShortcut=null;addingStop=false;((InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);});
        dialog.show();dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);input.requestFocus();
    }
    private void showResults(LinearLayout list,List<NavPoint> places){
        list.removeAllViews();if(places.isEmpty()){TextView empty=label("Chưa có điểm lưu. Nhập địa điểm rồi bấm Tìm, hoặc dán tọa độ để chọn khi không có mạng.",14);empty.setPadding(0,dp(16),0,dp(16));list.addView(empty);return;}
        for(NavPoint place:places){TextView item=label(place.title()+(place.address.isEmpty()?"":"\n"+place.address),15);item.setPadding(dp(10),dp(12),dp(10),dp(12));item.setMaxLines(3);item.setEllipsize(TextUtils.TruncateAt.END);item.setContentDescription("Chọn điểm đến "+place.title());item.setOnClickListener(v->{choose(place);if(searchDialog!=null)searchDialog.dismiss();});list.addView(item,new LinearLayout.LayoutParams(-1,-2));}
    }
    private void choose(NavPoint point){
        if(assigningShortcut!=null){writePlaces(assigningShortcut,java.util.Collections.singletonList(point));assigningShortcut=null;toast("Đã lưu lối tắt");}
        if(addingStop){addingStop=false;if(navigating){toast("Dừng dẫn đường trước khi sửa điểm dừng");return;}
            if(selected==null){host.pickPlace(point);}else if(remainingStops.isEmpty()){
                NavPoint finalPoint=selected,origin=manualOrigin;List<NavPoint> keep=new ArrayList<>(remainingStops);host.pickPlace(point);manualOrigin=origin;remainingStops.addAll(keep);remainingStops.add(finalPoint);requestRoute(false);
            }else {remainingStops.add(remainingStops.size()-1,point);refresh();}
            totalLegs=remainingStops.size()+1;refresh();
        }else host.pickPlace(point);remember(point,false);
    }

    @Override public PoiPanel.Snapshot snapshot(){
        NavPoint end=remainingStops.isEmpty()?selected:remainingStops.get(remainingStops.size()-1);
        double from=route==null||!navigating||reading==null?0:route.geometryMeters*Math.max(0,Math.min(1,1-reading.remainingMeters/route.meters));
        Location gps=host.navigationFix();NavPoint origin=null;String source="";
        if(navigating){if(gps!=null){origin=position(gps);source="GPS";}}
        else if(manualOrigin!=null){origin=manualOrigin;source="Điểm xuất phát xem trước";}
        else if(gps!=null){origin=position(gps);source="GPS";}
        else if(route!=null){origin=route.points.get(0);source="Điểm xuất phát tuyến xem trước";}
        List<NavPoint> targets=new ArrayList<>();if(selected!=null&&!(navigating&&waitingAtStop))targets.add(selected);targets.addAll(remainingStops);
        return new PoiPanel.Snapshot(route,selected,end,from,navigating,gps!=null,routePending,origin,targets,waitingAtStop,source);
    }
    @Override public void addPoiStop(vn.tx8.map.core.Poi poi){
        if(selected==null){toast("Chọn điểm đến trước khi thêm điểm dừng");return;}
        if(!MapNetwork.online(activity)){toast("Kết nối Internet để tính đường đến điểm dừng");return;}
        if(remainingStops.size()>=5){toast("Tối đa 5 điểm dừng");return;}
        if(NavPoint.distance(selected,poi.point)<20){toast("Điểm này đã là đích của chặng");return;}
        for(NavPoint p:remainingStops)if(NavPoint.distance(p,poi.point)<20){toast("Điểm này đã có trong hành trình");return;}
        if(navigating){
            if(!NavigationService.addStop(poi.point)){toast("Cần GPS chính xác và chờ tính xong tuyến để thêm điểm dừng");return;}
            remember(poi.point,false);toast("Đang tính tuyến đến điểm dừng…");return;
        }
        NavPoint origin=manualOrigin;List<NavPoint> queue=new ArrayList<>();queue.add(selected);queue.addAll(remainingStops);
        host.pickPlace(poi.point);manualOrigin=origin;remainingStops.addAll(queue);totalLegs=queue.size()+1;remember(poi.point,false);requestRoute(false);
    }
    @Override public void goToPoi(vn.tx8.map.core.Poi poi){if(navigating)manualOrigin=null;host.pickPlace(poi.point);remember(poi.point,false);requestRoute(false);}
    private void primaryAction(){
        if(routePending){if(NavigationService.running())NavigationService.cancelCalculation();else cancelRoute();refresh();return;}
        if(routeError){if(NavigationService.running()){if(MapNetwork.online(activity))NavigationService.retry();else toast("Kết nối Internet để tính lại tuyến");}else requestRoute(false);return;}
        if(navigating&&waitingAtStop){
            if(!MapNetwork.online(activity)){toast("Kết nối Internet để tính chặng tiếp theo");return;}
            NavigationService.retry();if(host.navigationFix()==null){host.locateForJourney();toast("Cần GPS chính xác để đi tiếp");}return;
        }
        if(navigating){stopNavigation();navigating=false;arrived=false;reading=null;host.follow(false);refresh();return;}
        if(route==null||arrived){requestRoute(false);return;}
        Location fix=host.navigationFix();
        if(fix==null||activity.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){host.locateForJourney();toast("Cần GPS chính xác để bắt đầu dẫn đường");return;}
        NavPoint here=position(fix);
        if(manualOrigin!=null||NavPoint.distance(here,route.points.get(0))>150){
            menuDialog=new AlertDialog.Builder(activity).setTitle("Bắt đầu từ vị trí xe")
                .setMessage("Tính lại tuyến từ GPS hiện tại trước khi bắt đầu?")
                .setPositiveButton("Dùng GPS",(d,w)->{manualOrigin=null;requestRoute(false);}).setNegativeButton("Đóng",null).show();return;
        }
        try{
            serviceAttached=true;navigating=true;arrived=false;reading=null;
            NavigationService.begin(activity,route,selected,fix,remainingStops);host.follow(true);refresh();
        }catch(RuntimeException e){serviceAttached=false;navigating=false;toast("Chưa khởi động được dẫn đường. Mở Home rồi thử lại.");refresh();}
    }
    private void requestRoute(boolean reroute){
        if(selected==null||destroyed||!foreground)return;
        if(!MapNetwork.online(activity)){toast("Kết nối Internet để tính tuyến mới");return;}
        Location fix=host.navigationFix();NavPoint from=reroute||manualOrigin==null?(fix==null?null:position(fix)):manualOrigin;
        if(from==null){menuDialog=new AlertDialog.Builder(activity).setTitle("Chọn điểm xuất phát")
            .setMessage("Bật GPS để tính tuyến từ xe. Để xem trước khi chưa có GPS, nhấn giữ một điểm trên bản đồ rồi chọn Làm điểm xuất phát; sau đó chọn điểm đến.")
            .setPositiveButton("Bật vị trí",(d,w)->host.locateForJourney()).setNegativeButton("Đóng",null).show();return;}
        cancelRoute();final int generation=routeGeneration;final MapDataClient.Request request=new MapDataClient.Request();routeRequest=request;routePending=true;routeError=false;errorText="";
        if(reroute)lastReroute=SystemClock.elapsedRealtime();refresh();NavPoint to=selected;
        worker.execute(()->{try{List<RoutePlan> choices=client.routes(from,to,!reroute,request);RoutePlan plan=choices.get(0);handler.post(()->{
            if(destroyed||!foreground||request.cancelled()||generation!=routeGeneration)return;
            routeRequest=null;routePending=false;alternatives=choices;route=plan;progress=new RouteProgress(plan);reading=null;arrived=false;offRouteSamples=0;arrivalSamples=0;lastFixNanos=0;
            if(!reroute){navigating=false;host.follow(false);fitRoute();}else {Location latest=host.navigationFix();if(latest!=null)onLocation(latest);}
            drawRoute();refresh();
        });}catch(Exception error){handler.post(()->{
            if(destroyed||!foreground||request.cancelled()||generation!=routeGeneration)return;
            routeRequest=null;routePending=false;routeError=true;errorText=networkError(error);refresh();
        });}});
    }
    private void stopNavigation(){if(serviceAttached||NavigationService.running())NavigationService.end(activity);serviceAttached=false;}
    public void syncNavigation(NavigationService.State state){
        if(state==null){if(serviceAttached){serviceAttached=false;navigating=false;waitingAtStop=false;routePending=false;routeError=false;refresh();}return;}
        if(!state.running&&!serviceAttached)return;
        serviceAttached=true;boolean changed=route!=state.route;route=state.route;selected=state.destination;
        reading=state.reading;waitingAtStop=state.waiting;completedLegs=state.completed;totalLegs=state.totalLegs;remainingStops.clear();remainingStops.addAll(state.remaining);navigating=state.running;arrived=state.arrived;routePending=state.pending;routeError=state.error;errorText=state.message;
        if(changed){alternatives.clear();drawRoute();}if(arrived){serviceAttached=false;host.follow(false);}refresh();
    }
    public void overview(){if(route!=null){host.follow(false);fitRoute();}}
    public double nextTurnMeters(){return reading==null?Double.POSITIVE_INFINITY:reading.nextMeters;}
    public void onLocation(Location fix){refresh();}
    public void refresh(){
        if(destroyed)return;
        poiPanel.contextChanged();boolean active=navigating;host.showRouteOverview(route!=null);
        search.setVisibility(active?GONE:VISIBLE);maneuver.setVisibility(active?VISIBLE:GONE);host.journeyStatusOffset(active?100:68);
        search.setText(manualOrigin==null?"⌕   Tìm địa điểm hoặc địa chỉ":"⌕   Tìm điểm đến · từ "+manualOrigin.title());search.setSingleLine();search.setEllipsize(TextUtils.TruncateAt.END);
        card.setVisibility(selected==null?GONE:VISIBLE);if(selected==null)return;
        title.setText((totalLegs>1?"Chặng "+(completedLegs+1)+"/"+totalLegs+" · ":"")+selected.title());coordinates.setVisibility(route==null?VISIBLE:GONE);
        String detail;
        if(routePending)detail=navigating?"Đang tính lại tuyến từ vị trí xe…":"Đang tính tuyến ô tô…";
        else if(routeError)detail=errorText;
        else if(arrived)detail="Đã đến điểm đích";
        else if(waitingAtStop)detail="Đã đến điểm dừng · Tiếp tục khi bạn sẵn sàng";
        else if(route==null)detail=manualOrigin==null?"Xuất phát từ GPS của xe":"Xuất phát: "+manualOrigin.title();
        else {
            boolean gpsReady=host.navigationFix()!=null;
            double meters=navigating&&reading!=null?reading.remainingMeters:route.meters;
            double seconds=navigating&&reading!=null?reading.remainingSeconds:route.seconds;
            String eta=new SimpleDateFormat("HH:mm",new Locale("vi","VN")).format(new Date(System.currentTimeMillis()+(long)(seconds*1000)));
            detail=distance(meters)+"  ·  "+duration(seconds)+"  ·  "+(navigating&&!gpsReady?"Chờ GPS":"đến "+eta);
            if(!navigating)detail+="  ·  Ước tính chặng này"+(client.avoidTolls()||client.avoidMotorways()?" · "+roadOptionsText():" · Chưa tính giao thông");
        }
        summary.setText(detail);summary.setTextColor(summaryColor());
        primary.setText(routePending?"Hủy":routeError?"Thử lại":navigating?(waitingAtStop?"Tiếp tục":"Dừng"):(route==null||arrived?"Đường đi":"Bắt đầu"));
        primary.setContentDescription(routePending?"Hủy tính tuyến":routeError?"Thử tính lại tuyến":navigating?(waitingAtStop?"Tiếp tục chặng tiếp theo":"Dừng dẫn đường"):route==null?"Tính tuyến ô tô":"Bắt đầu dẫn đường");
        secondary.setText(route==null?(isSaved(selected)?"Đã lưu":"Lưu điểm"):(!navigating&&alternatives.size()>1?"Tuyến khác":"Các bước"));
        if(active){
            Location fix=host.navigationFix();
            String instruction=waitingAtStop?"✓  Đã đến điểm dừng · Bấm Tiếp tục":fix==null?"Đang chờ GPS chính xác…":routePending?"Đang tìm tuyến phù hợp…"
                :reading!=null&&reading.offRoute?"Bạn đang ngoài tuyến · "+(!MapNetwork.online(activity)?"Chờ kết nối để tính lại":routeError?"Thử tính lại":"Đang xác định lại")
                :reading!=null&&reading.next!=null?instruction(reading):"Tiếp tục theo tuyến đường";
            maneuver.setText(instruction);
        }
    }
    private static String instruction(RouteProgress.Reading reading){
        String text=reading.next.arrow()+"  "+distance(reading.nextMeters)+" · "+reading.next.instruction();
        String lanes=reading.nextMeters<=450?reading.next.lanes():"";
        if(!lanes.isEmpty())text+="\n"+lanes;
        if(reading.then!=null&&reading.nextMeters<=250)text+="\nSau đó "+reading.then.arrow()+" "+reading.then.instruction();
        return text;
    }
    private void fitRoute(){
        if(route==null||host.renderer()==null)return;
        List<LatLng> bounds=new ArrayList<>();for(NavPoint point:route.points)bounds.add(new LatLng(point.latitude,point.longitude));
        try{host.renderer().easeCamera(CameraUpdateFactory.newLatLngBounds(new LatLngBounds.Builder().includes(bounds).build(),0d,0d,dp(24),dp(110),dp(92),dp(172)),700);}catch(RuntimeException ignored){}
    }
    private void drawRoute(){
        MapLibreMap map=host.renderer();if(map==null)return;Style style=map.getStyle();if(style==null||!style.isFullyLoaded())return;
        GeoJsonSource source=style.getSourceAs(SOURCE);
        if(route==null){if(style.getLayer(LINE)!=null)style.removeLayer(LINE);if(style.getLayer(OUTLINE)!=null)style.removeLayer(OUTLINE);if(source!=null)style.removeSource(SOURCE);return;}
        List<Point> points=new ArrayList<>();for(NavPoint p:route.points)points.add(Point.fromLngLat(p.longitude,p.latitude));
        Feature feature=Feature.fromGeometry(LineString.fromLngLats(points));
        if(source!=null){source.setGeoJson(feature);return;}
        style.addSource(new GeoJsonSource(SOURCE,feature));
        LineLayer casing=new LineLayer(OUTLINE,SOURCE).withProperties(lineColor(0xff144e72),lineWidth(10f),lineJoin("round"),lineCap("round"));
        LineLayer line=new LineLayer(LINE,SOURCE).withProperties(lineColor(0xff34b5ed),lineWidth(6f),lineJoin("round"),lineCap("round"));
        // Keep all provider roads below the route, and the GPS puck / destination marker above it.
        String below=null;
        for(Layer layer:style.getLayers()){
            String id=layer.getId();
            if(id.startsWith("mapbox-location-")||id.contains(".annotations")){below=id;break;}
        }
        if(below==null){style.addLayer(casing);style.addLayer(line);}else {style.addLayerBelow(casing,below);style.addLayerBelow(line,below);}
    }
    public void showPlaceMenu(){
        if(selected==null){showServices();return;}
        menuDialog=new AlertDialog.Builder(activity).setTitle(selected.title()).setItems(new String[]{"Tính lại tuyến ô tô",isSaved(selected)?"Bỏ lưu địa điểm":"Lưu địa điểm","Làm điểm xuất phát","Sao chép tọa độ","Bỏ ghim và dừng tuyến","Nguồn bản đồ","Chọn tuyến khác","Thêm điểm dừng","Sắp xếp điểm dừng","Đặt làm Nhà","Đặt làm Công ty","Đổi tên địa điểm","Giao diện bản đồ","Các bước dẫn đường","Cây xăng & bãi đỗ","Tùy chọn tuyến","Bản đồ ngoại tuyến","Giao thông trực tiếp"},(d,index)->{
            if(index==0){if(NavigationService.running())NavigationService.retry();else requestRoute(false);}else if(index==1)toggleSave();else if(index==2){NavPoint origin=selected;host.clearJourneyPin();manualOrigin=origin;refresh();toast("Đã chọn điểm xuất phát. Chọn tiếp điểm đến.");}
            else if(index==3)((ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Tọa độ",selected.coordinates()));
            else if(index==4){manualOrigin=null;host.clearJourneyPin();}else if(index==5)showServices();else if(index==6)showAlternatives();else if(index==7){if(navigating)toast("Dừng dẫn đường trước khi sửa điểm dừng");else if(remainingStops.size()>=5)toast("Tối đa 5 điểm dừng");else {addingStop=true;openSearch();}}else if(index==8)editStops();else if(index==9||index==10)setShortcut(index==9?"home":"work");else if(index==11)renamePlace();else if(index==12)host.displayOptions();else if(index==13)showSteps();else if(index==14)poiPanel.open();else if(index==15)showRoadOptions();else if(index==16)host.showOfflineMaps(route);else traffic.show();
        }).setNegativeButton("Đóng",null).show();
    }
    private void showAlternatives(){
        if(navigating){toast("Dừng dẫn đường để chọn lại tuyến");return;}
        if(alternatives.size()<2){toast("Máy chủ chỉ trả về một tuyến phù hợp");return;}
        RoutePlan reference=alternatives.get(0);
        String[] items=new String[alternatives.size()];
        for(int i=0;i<items.length;i++){
            RoutePlan p=alternatives.get(i);
            String delta=i==0?"Tuyến tham chiếu":signed(p.meters-reference.meters,1000,"km")+" · "+signed(p.seconds-reference.seconds,60,"phút");
            items[i]=(p==route?"✓ ":"")+"Tuyến "+(i+1)+" · "+duration(p.seconds)+" · "+distance(p.meters)+"\n"+delta;
        }
        menuDialog=new AlertDialog.Builder(activity).setTitle("So sánh tuyến · "+roadOptionsText()).setItems(items,(d,i)->{route=alternatives.get(i);progress=new RouteProgress(route);reading=null;drawRoute();fitRoute();refresh();})
                .setNeutralButton("Tùy chọn tuyến",(d,w)->showRoadOptions()).setNegativeButton("Đóng",null).show();
    }
    private static String signed(double value,int units,String name){return String.format(new Locale("vi","VN"),"%+.1f %s",value/units,name);}
    private String roadOptionsText(){
        if(client.avoidTolls())return client.avoidMotorways()?"Tránh phí và cao tốc":"Tránh phí";
        return client.avoidMotorways()?"Tránh cao tốc":"Thông thường";
    }
    private void showRoadOptions(){
        if(navigating){toast("Dừng dẫn đường để đổi tùy chọn tuyến");return;}
        boolean[] chosen={client.avoidTolls(),client.avoidMotorways()};
        menuDialog=new AlertDialog.Builder(activity).setTitle("Tùy chọn tuyến ô tô")
                .setMultiChoiceItems(new String[]{"Tránh đường thu phí","Tránh cao tốc"},chosen,(d,i,checked)->chosen[i]=checked)
                .setPositiveButton("Áp dụng",(d,w)->{
                    if(chosen[0]==client.avoidTolls()&&chosen[1]==client.avoidMotorways())return;
                    if(route!=null&&!MapNetwork.online(activity)){toast("Kết nối Internet để tính tuyến với tùy chọn mới");return;}
                    cancelRoute();client.setRoadOptions(chosen[0],chosen[1]);
                    alternatives.clear();route=null;progress=null;reading=null;routeError=false;errorText="";arrived=false;
                    drawRoute();refresh();if(selected!=null)requestRoute(false);
                }).setNegativeButton("Hủy",null).show();
    }
    private void editStops(){
        if(navigating){toast("Dừng dẫn đường trước khi sửa điểm dừng");return;}
        List<NavPoint> all=new ArrayList<>();if(selected!=null)all.add(selected);all.addAll(remainingStops);String[] names=new String[all.size()];
        for(int i=0;i<names.length;i++)names[i]=(i==names.length-1?"Đích":"Dừng "+(i+1))+" · "+all.get(i).title();
        menuDialog=new AlertDialog.Builder(activity).setTitle("Điểm dừng · ETA tính riêng từng chặng").setItems(names,(d,i)->{
            menuDialog=new AlertDialog.Builder(activity).setTitle(all.get(i).title()).setItems(new String[]{"Đưa lên trước","Đưa xuống sau","Bỏ điểm này"},(dialog,action)->{
                if(action==0&&i>0)java.util.Collections.swap(all,i,i-1);else if(action==1&&i<all.size()-1)java.util.Collections.swap(all,i,i+1);else if(action==2)all.remove(i);else return;
                if(all.isEmpty()){host.clearJourneyPin();return;}
                NavPoint first=all.remove(0);NavPoint origin=manualOrigin;host.pickPlace(first);manualOrigin=origin;remainingStops.addAll(all);totalLegs=remainingStops.size()+1;requestRoute(false);
            }).setNegativeButton("Đóng",null).show();
        }).setNegativeButton("Đóng",null).show();
    }
    public void showSteps(){
        if(route==null)return;String[] items=new String[route.steps.size()];for(int i=0;i<items.length;i++){RoutePlan.Step step=route.steps.get(i);items[i]=distance(step.atMeters)+" · "+step.instruction()+(step.lanes().isEmpty()?"":"\n"+step.lanes());}
        menuDialog=new AlertDialog.Builder(activity).setTitle("Các bước · "+distance(route.meters)).setItems(items,(d,index)->{
            RoutePlan.Step step=route.steps.get(index);host.follow(false);if(host.renderer()!=null)host.renderer().easeCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(step.point.latitude,step.point.longitude),17),600);
        }).setPositiveButton("Đóng",null).setNeutralButton("OSM / sửa bản đồ",(d,w)->activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/fixthemap")))).show();
    }
    public void showServices(){
        menuDialog=new AlertDialog.Builder(activity).setTitle("Cài đặt bản đồ")
                .setItems(new String[]{"Tùy chọn tuyến","Bản đồ ngoại tuyến","Giao thông trực tiếp","Giao diện bản đồ","Máy chủ tìm kiếm và tuyến","Nguồn dữ liệu"},(d,i)->{
                    if(i==0)showRoadOptions();else if(i==1)host.showOfflineMaps(route);else if(i==2)traffic.show();else if(i==3)host.displayOptions();else if(i==4)editServices();else showProviderInfo();
                }).setNegativeButton("Đóng",null).show();
    }
    private void showProviderInfo(){
        menuDialog=new AlertDialog.Builder(activity).setTitle("Nguồn bản đồ")
            .setMessage("Bản đồ nền: OpenFreeMap / OpenStreetMap (qua Internet).\n\nTìm địa điểm: Photon / dữ liệu OpenStreetMap. Tuyến ô tô: OSRM / FOSSGIS. Cây xăng/bãi đỗ: dữ liệu OSM qua Overpass (mặc định VK Maps). Máy chủ cộng đồng dành cho sử dụng nhẹ, không bảo đảm luôn sẵn sàng.\n\nChỉ tìm khi bấm Tìm; có cache và giới hạn yêu cầu. Tiện ích lưu tối đa 24 giờ; dọc tối đa 30km chặng phía trước hoặc bán kính 2km quanh đích cuối, tối đa20 kết quả. Khoảng cách tới tuyến/đích là hình học. So sánh đường ghé dùng tuyến OSRM tính lại từ cùng điểm xuất phát, giữ các điểm dừng còn lại; mỗi lần tối đa3 điểm, có thể tính thêm. Chênh lệch thời gian chỉ là lái xe, chưa có giao thông trực tiếp và chưa tính dừng/đổ xăng/đỗ xe; chưa có chỗ trống/mở cửa trực tiếp. Vùng tuyến hoặc tọa độ đích được gửi đến Overpass khi tìm tiện ích. Tính lại tự động tối đa một lần/phút khi đã xác nhận lệch tuyến. Từ khóa, vùng tìm và tọa độ đầu/cuối được gửi đến máy chủ để trả kết quả.\n\nThời gian đến là ước tính, chưa có giao thông trực tiếp. Dẫn đường tiếp tục khi mở nhạc hoặc điện thoại, với thông báo có nút Dừng. Sau khi Android/OEM đóng tiến trình, hãy chọn lại điểm đến gần đây; không tự khôi phục từ GPS cũ. Có thể đổi sang máy chủ Photon/OSRM/Overpass HTTPS riêng.")
            .setPositiveButton("Đóng",null).setNeutralButton("Đổi máy chủ",(d,w)->editServices()).setNegativeButton("OSM / sửa bản đồ",(d,w)->activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/fixthemap")))).show();
    }
    private void editServices(){
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(20),0,dp(20),0);
        body.addView(label("Photon · URL kết thúc bằng /api/",12));EditText photon=new EditText(activity);photon.setSingleLine();photon.setText(client.searchEndpoint());body.addView(photon);
        body.addView(label("OSRM · URL kết thúc bằng /route/v1/driving/",12));EditText osrm=new EditText(activity);osrm.setSingleLine();osrm.setText(client.routeEndpoint());body.addView(osrm);
        PoiDataClient poiClient=new PoiDataClient(activity);body.addView(label("Overpass · URL đầy đủ /api/interpreter",12));EditText overpass=new EditText(activity);overpass.setSingleLine();overpass.setText(poiClient.endpoint());body.addView(overpass);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Máy chủ HTTPS").setView(body).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).setNeutralButton("Mặc định",(d,w)->{cancelSearch();cancelRoute();client.setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);poiClient.setEndpoint(PoiDataClient.DEFAULT);poiPanel.pause();NavigationService.cancelCalculation();refresh();}).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{String poiEndpoint=PoiDataClient.validateEndpoint(overpass.getText().toString());client.setEndpoints(photon.getText().toString(),osrm.getText().toString());poiClient.setEndpoint(poiEndpoint);poiPanel.pause();NavigationService.cancelCalculation();cancelSearch();cancelRoute();dialog.dismiss();refresh();}catch(IllegalArgumentException error){photon.setError(error.getMessage());}}));dialog.show();
    }
    private void setShortcut(String key){
        if(selected==null)return;writePlaces(key,java.util.Collections.singletonList(selected));toast("Đã đặt làm "+(key.equals("home")?"Nhà":"Công ty"));
    }
    private void renamePlace(){
        if(selected==null)return;if(navigating){toast("Dừng dẫn đường trước khi đổi tên");return;}
        NavPoint old=selected;renameDialog(old,()->{selected=renamedPoint;hostLabelOnly(renamedPoint);refresh();});
    }
    private NavPoint renamedPoint;
    private void hostLabelOnly(NavPoint p){rename(p.name,p.address);}
    private void renameDialog(NavPoint old,Runnable complete){
        EditText name=new EditText(activity);name.setSingleLine();name.setText(old.title());name.setSelectAllOnFocus(true);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Tên địa điểm").setView(name).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String value=name.getText().toString().trim();if(value.isEmpty()){name.setError("Nhập tên địa điểm");return;}
            renamedPoint=new NavPoint(old.latitude,old.longitude,value,old.address);boolean found=false;
            for(String key:new String[]{"saved","recent","home","work"}){List<NavPoint> list=readPlaces(key);boolean changed=false;for(int i=0;i<list.size();i++)if(NavPoint.distance(old,list.get(i))<10){list.set(i,renamedPoint);changed=true;found=true;}if(changed)writePlaces(key,list);}
            if(!found)remember(renamedPoint,true);dialog.dismiss();complete.run();
        }));dialog.show();
    }
    private void managePlaces(){
        List<NavPoint> values=readPlaces("saved");String[] names=new String[values.size()];for(int i=0;i<names.length;i++)names[i]=values.get(i).title();
        menuDialog=new AlertDialog.Builder(activity).setTitle("Điểm đã lưu · "+values.size()).setItems(names,(d,i)->{
            NavPoint point=values.get(i);menuDialog=new AlertDialog.Builder(activity).setTitle(point.title()).setItems(new String[]{"Đi đến đây","Đổi tên","Đưa lên trước","Đưa xuống sau","Bỏ lưu"},(dialog,action)->{
                if(action==0){choose(point);requestRoute(false);}else if(action==1)renameDialog(point,()->managePlaces());else {
                    if(action==2&&i>0)java.util.Collections.swap(values,i,i-1);else if(action==3&&i<values.size()-1)java.util.Collections.swap(values,i,i+1);else if(action==4)values.remove(i);writePlaces("saved",values);managePlaces();
                }
            }).setNegativeButton("Đóng",null).show();
        }).setNegativeButton("Đóng",null).setNeutralButton("Sao lưu",(d,w)->new AlertDialog.Builder(activity).setTitle("Sao lưu địa điểm trên máy").setItems(new String[]{"Xuất tệp JSON","Nhập tệp JSON"},(dialog,i)->{
            Intent intent=new Intent(i==0?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");if(i==0)intent.putExtra(Intent.EXTRA_TITLE,"MG-Home-dia-diem.json");
            try{activity.startActivityForResult(intent,i==0?671:672);}catch(RuntimeException e){toast("Thiết bị chưa có ứng dụng chọn tệp");}
        }).show()).show();
    }
    public void documentResult(int request,int result,Intent data){
        if((request!=671&&request!=672)||result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        android.content.ContentResolver resolver=activity.getContentResolver();Uri uri=data.getData();
        worker.execute(()->{try{
            if(request==671){JSONObject out=new JSONObject().put("format","mg-home-places-v1");for(String key:new String[]{"saved","recent","home","work"})out.put(key,new JSONArray(saved.getString(key,"[]")));
                try(java.io.OutputStream stream=resolver.openOutputStream(uri,"wt")){if(stream==null)throw new java.io.IOException();stream.write(out.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
                handler.post(()->{if(!destroyed)toast("Đã xuất địa điểm");});
            }else {
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();try(java.io.InputStream in=resolver.openInputStream(uri)){if(in==null)throw new java.io.IOException();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>65536)throw new java.io.IOException();bytes.write(b,0,n);}}
                JSONObject in=validatedBackup(new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
                handler.post(()->{if(destroyed||!foreground)return;menuDialog=new AlertDialog.Builder(activity).setTitle("Nhập địa điểm?").setMessage("Thay thế Nhà, Công ty, điểm lưu và lịch sử hiện tại bằng nội dung tệp đã chọn.")
                    .setPositiveButton("Nhập",(d,w)->{SharedPreferences.Editor e=saved.edit();for(String key:new String[]{"saved","recent","home","work"})e.putString(key,in.optJSONArray(key).toString());e.apply();refresh();toast("Đã nhập địa điểm");}).setNegativeButton("Hủy",null).show();});
            }
        }catch(Exception e){handler.post(()->{if(!destroyed)toast("Không đọc/ghi được tệp địa điểm hợp lệ");});}});
    }
    public static JSONObject validatedBackup(String text)throws Exception{
        if(text.length()>65536)throw new IllegalArgumentException();JSONObject in=new JSONObject(text);if(!"mg-home-places-v1".equals(in.optString("format")))throw new IllegalArgumentException();JSONObject out=new JSONObject();
        for(String key:new String[]{"saved","recent","home","work"}){JSONArray a=in.getJSONArray(key);if(a.length()>(key.equals("home")||key.equals("work")?1:20))throw new IllegalArgumentException();JSONArray clean=new JSONArray();
            for(int i=0;i<a.length();i++){JSONObject item=a.getJSONObject(i);String name=item.optString("name",""),address=item.optString("address","");if(name.length()>150||address.length()>1000)throw new IllegalArgumentException();NavPoint p=new NavPoint(item.getDouble("lat"),item.getDouble("lon"),name,address);clean.put(new JSONObject().put("lat",p.latitude).put("lon",p.longitude).put("name",p.name).put("address",p.address));}out.put(key,clean);
        }return out;
    }
    private List<NavPoint> localPlaces(){List<NavPoint> result=new ArrayList<>();result.addAll(readPlaces("home"));result.addAll(readPlaces("work"));result.addAll(readPlaces("saved"));for(NavPoint p:readPlaces("recent")){boolean found=false;for(NavPoint q:result)if(NavPoint.distance(p,q)<10){found=true;break;}if(!found)result.add(p);}return result;}
    private List<NavPoint> readPlaces(String key){List<NavPoint> points=new ArrayList<>();try{JSONArray a=new JSONArray(saved.getString(key,"[]"));for(int i=0;i<Math.min(a.length(),20);i++){JSONObject p=a.getJSONObject(i);points.add(new NavPoint(p.getDouble("lat"),p.getDouble("lon"),p.optString("name",""),p.optString("address","")));}}catch(Exception ignored){}return points;}
    private boolean isSaved(NavPoint point){for(NavPoint p:readPlaces("saved"))if(NavPoint.distance(p,point)<10)return true;return false;}
    private void remember(NavPoint point,boolean bookmark){String key=bookmark?"saved":"recent";List<NavPoint> list=readPlaces(key);for(int i=list.size()-1;i>=0;i--)if(NavPoint.distance(point,list.get(i))<10)list.remove(i);list.add(0,point);writePlaces(key,list);}
    private void writePlaces(String key,List<NavPoint> list){JSONArray a=new JSONArray();for(int i=0;i<Math.min(list.size(),20);i++){NavPoint p=list.get(i);try{a.put(new JSONObject().put("lat",p.latitude).put("lon",p.longitude).put("name",p.name).put("address",p.address));}catch(Exception ignored){}}saved.edit().putString(key,a.toString()).apply();}
    private void toggleSave(){if(selected==null)return;if(isSaved(selected)){List<NavPoint> list=readPlaces("saved");for(int i=list.size()-1;i>=0;i--)if(NavPoint.distance(selected,list.get(i))<10)list.remove(i);writePlaces("saved",list);}else remember(selected,true);refresh();}
    public void applyTheme(boolean value){poiPanel.applyTheme(value);light=value;search.setTextColor(foregroundColor());maneuver.setTextColor(foregroundColor());title.setTextColor(foregroundColor());summary.setTextColor(summaryColor());
        search.setBackground(background());maneuver.setBackground(background());card.setBackground(background());primary.setTextColor(light?0xff087399:0xff6bc4e6);secondary.setTextColor(foregroundColor());utilities.setTextColor(foregroundColor());more.setTextColor(foregroundColor());}
    private TextView action(LinearLayout row,String text,Runnable action,float weight){TextView v=label(text,13);v.setGravity(Gravity.CENTER);v.setFocusable(true);v.setOnClickListener(view->action.run());row.addView(v,new LinearLayout.LayoutParams(0,dp(48),weight));return v;}
    private TextView label(String value,int size){TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);t.setTypeface(Typeface.create("sans-serif-medium",0));t.setIncludeFontPadding(false);t.setTextColor(foregroundColor());return t;}
    private GradientDrawable background(){GradientDrawable d=new GradientDrawable();d.setColor(light?0xfaffffff:0xfa21313e);d.setCornerRadius(dp(16));d.setStroke(dp(1),light?0x20000000:0x30ffffff);return d;}
    private int foregroundColor(){return light?0xff202e39:0xffe5eef5;}
    private int summaryColor(){return routeError?(light?0xff9b332f:0xffef9a93):secondaryColor();}
    private int secondaryColor(){return light?0xff5a6d7c:0xffafc1cf;}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private void toast(String text){Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}
    private static NavPoint position(Location fix){return new NavPoint(fix.getLatitude(),fix.getLongitude(),"Vị trí xe","");}
    public static String distance(double meters){return meters<1000?Math.round(Math.max(0,meters)/10)*10+" m":String.format(new Locale("vi","VN"),"%.1f km",meters/1000);}
    public static String duration(double seconds){int minutes=Math.max(1,(int)Math.ceil(seconds/60));return minutes<60?minutes+" phút":minutes/60+" giờ "+minutes%60+" phút";}
    private static String networkError(Exception error){
        if(error instanceof java.net.UnknownHostException||error instanceof java.net.SocketTimeoutException
                ||error instanceof java.net.SocketException||error instanceof javax.net.ssl.SSLException)
            return "Chưa kết nối được máy chủ. Kiểm tra Internet rồi thử lại.";
        if(error instanceof java.io.IOException&&error.getMessage()!=null)return error.getMessage();
        return "Dữ liệu máy chủ chưa hợp lệ. Thử lại hoặc đổi nguồn bản đồ.";
    }
}
