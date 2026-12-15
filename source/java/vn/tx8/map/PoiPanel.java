package vn.tx8.map;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.maplibre.android.annotations.*;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import vn.tx8.map.core.*;

/** Explicit POI discovery. Inspecting results never replaces a destination or stops guidance. */
public final class PoiPanel {
    public interface Trip {Snapshot snapshot();void addPoiStop(Poi poi);void goToPoi(Poi poi);}
    public static final class Snapshot {
        public final RoutePlan route;public final NavPoint current,destination,origin;public final double from;
        public final boolean navigating,gpsReady,busy,waiting;public final List<NavPoint> targets;public final String originSource;
        public Snapshot(RoutePlan r,NavPoint c,NavPoint d,double from,boolean n,boolean gps,boolean busy){this(r,c,d,from,n,gps,busy,null,c==null?Collections.emptyList():Collections.singletonList(c),false,"");}
        public Snapshot(RoutePlan r,NavPoint c,NavPoint d,double from,boolean n,boolean gps,boolean busy,NavPoint origin,List<NavPoint> targets,boolean waiting,String source){
            route=r;current=c;destination=d;this.from=from;navigating=n;gpsReady=gps;this.busy=busy;this.origin=origin;this.targets=Collections.unmodifiableList(new ArrayList<>(targets));this.waiting=waiting;originSource=source;
        }
        boolean matches(Snapshot other){if(other==null||route!=other.route||!same(current,other.current)||!same(destination,other.destination)||navigating!=other.navigating||waiting!=other.waiting||targets.size()!=other.targets.size())return false;
            for(int i=0;i<targets.size();i++)if(!same(targets.get(i),other.targets.get(i)))return false;return true;}
        private static boolean same(NavPoint a,NavPoint b){return a==b||(a!=null&&b!=null&&NavPoint.distance(a,b)<1);}
    }
    private final Activity activity;private final NativeMapPane host;private final Trip trip;private final PoiDataClient client;
    private final Handler main=new Handler(Looper.getMainLooper());private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Icon> icons=new HashMap<>();
    private final List<Marker> markers=new ArrayList<>();private final Map<Long,Poi> markerItems=new HashMap<>();
    private AlertDialog dialog,detailsDialog;private TextView state,submit;private LinearLayout results;
    private MapDataClient.Request request;private int generation;private boolean light,destroyed,along=true;
    private final MapDataClient routes;
    private TextView costState,compare,sort,detailCalculate;private Poi detailPoi;
    private final Map<String,Outcome> detours=new HashMap<>();private final Set<String> costLoading=new HashSet<>();
    private CostScope costScope;private MapDataClient.Request costRequest;private int costGeneration;private boolean sortCosts,active=true;
    private String category="all";private Snapshot context,pendingContext;private PoiArea area;private PoiDataClient.Result result;
    public PoiPanel(Activity activity,NativeMapPane host,Trip trip){this.activity=activity;this.host=host;this.trip=trip;client=new PoiDataClient(activity);routes=new MapDataClient(activity);light=activity.getSharedPreferences("tx8_home",0).getBoolean("light_theme",true);}
    public void open(){
        Snapshot snapshot=trip.snapshot();if(snapshot.destination==null){toast("Chọn điểm đến hoặc tính tuyến trước khi tìm tiện ích");return;}
        pause();active=true;if(snapshot.route==null)along=false;
        LinearLayout body=column();body.setPadding(dp(18),dp(6),dp(18),dp(8));
        LinearLayout categories=new LinearLayout(activity);body.addView(categories);final List<TextView> categoryButtons=new ArrayList<>();
        String[] types={"all","fuel","parking"},names={"Tất cả","Cây xăng","Bãi đỗ"};
        for(int i=0;i<types.length;i++){final String kind=types[i];TextView button=action(categories,names[i],()->{cancel();resetCosts("");category=kind;results.removeAllViews();state.setText("Bấm Tìm để lấy kết quả mới");for(int j=0;j<categoryButtons.size();j++)selected(categoryButtons.get(j),types[j].equals(category));});categoryButtons.add(button);selected(button,kind.equals(category));}
        LinearLayout modes=new LinearLayout(activity);body.addView(modes);TextView onRoute=action(modes,"Dọc chặng",null),nearEnd=action(modes,"Gần đích cuối",null);
        Runnable styleModes=()->{selected(onRoute,along);selected(nearEnd,!along);};
        onRoute.setEnabled(snapshot.route!=null);onRoute.setAlpha(snapshot.route==null?.4f:1);
        onRoute.setOnClickListener(v->{cancel();resetCosts("");along=true;styleModes.run();results.removeAllViews();state.setText("Bấm Tìm · tối đa 30km chặng phía trước, cách tuyến ≤800m");});
        nearEnd.setOnClickListener(v->{cancel();resetCosts("");along=false;styleModes.run();results.removeAllViews();state.setText("Bấm Tìm · bán kính 2km quanh đích cuối");});styleModes.run();
        LinearLayout costs=new LinearLayout(activity);body.addView(costs);compare=action(costs,"So sánh 3 điểm",()->compareBatch());sort=action(costs,"Ít thời gian thêm",()->{sortCosts=!sortCosts;selected(sort,sortCosts);renderResults();});selected(sort,sortCosts);
        costState=label("Bấm So sánh để tính km/phút lái tăng thêm",11);costState.setPadding(0,dp(6),0,dp(4));body.addView(costState);
        state=label(along?"Bấm Tìm · tối đa 30km chặng phía trước, cách tuyến ≤800m":"Bấm Tìm · bán kính 2km quanh đích cuối",12);state.setPadding(0,dp(10),0,dp(8));body.addView(state);
        ScrollView scroll=new ScrollView(activity);results=column();scroll.addView(results);body.addView(scroll,new LinearLayout.LayoutParams(-1,dp(196)));
        TextView source=label("© OpenStreetMap · Khoảng cách tới tuyến/đích là đường thẳng. Đường ghé dùng tuyến ô tô tính lại; chưa có giao thông trực tiếp, thời gian dừng hoặc chỗ trống/mở cửa trực tiếp.",11);source.setPadding(0,dp(8),0,0);body.addView(source);
        dialog=new AlertDialog.Builder(activity).setTitle("Cây xăng & bãi đỗ").setView(body).setPositiveButton("Tìm",null).setNegativeButton("Đóng",null).setNeutralButton("Xem bản đồ",null).create();
        dialog.setOnShowListener(d->{submit=dialog.getButton(AlertDialog.BUTTON_POSITIVE);submit.setOnClickListener(v->search());dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{showOverview();dialog.dismiss();});});
        dialog.setOnDismissListener(d->{cancel();});dialog.show();
    }
    private void search(){
        cancel();Snapshot snapshot=trip.snapshot();if(snapshot.busy){state.setText("Chờ tính xong tuyến rồi tìm tiện ích");return;}
        if(along&&(snapshot.route==null||(snapshot.navigating&&!snapshot.gpsReady))){state.setText(snapshot.route==null?"Tính tuyến trước khi tìm dọc chặng":"Cần GPS chính xác để xác định phần tuyến phía trước");return;}
        final PoiArea searchArea;try{searchArea=along?PoiArea.along(snapshot.route,snapshot.from):PoiArea.near(snapshot.destination);}catch(IllegalArgumentException e){state.setText(e.getMessage());return;}
        resetCosts("");clearMarkers();result=null;final String kind=category;final MapDataClient.Request task=new MapDataClient.Request();request=task;pendingContext=snapshot;final int token=generation;
        state.setText("Đang tìm… · "+searchArea.label());results.removeAllViews();submit.setText("Hủy");submit.setOnClickListener(v->{cancel();state.setText("Đã hủy tìm tiện ích");});
        worker.execute(()->{try{PoiDataClient.Result found=client.search(searchArea,kind,task);main.post(()->{
            if(destroyed||task.cancelled()||token!=generation||dialog==null||!dialog.isShowing())return;
            resetSubmit();request=null;pendingContext=null;if(!snapshot.matches(trip.snapshot())){state.setText("Hành trình đã đổi. Bấm Tìm để cập nhật.");return;}
            context=snapshot;area=searchArea;result=found;
            String time=new SimpleDateFormat("dd/MM HH:mm",new Locale("vi","VN")).format(new Date(found.fetchedAt));
            state.setText(searchArea.label()+"\n"+(found.items.isEmpty()?"Không có kết quả phù hợp trong dữ liệu OSM":"Có "+found.items.size()+" điểm")+(found.limited?" · Hiển thị giới hạn":"")+" · "+(found.cached?"Lưu lúc ":"Tìm lúc ")+time);
            renderResults();draw();
        });}catch(Exception e){main.post(()->{if(!destroyed&&!task.cancelled()&&token==generation&&dialog!=null&&dialog.isShowing()){
            request=null;pendingContext=null;resetSubmit();String message=e instanceof java.io.IOException&&e.getMessage()!=null&&! (e instanceof java.net.SocketException)&&!(e instanceof java.net.UnknownHostException)&&!(e instanceof java.net.SocketTimeoutException)?e.getMessage():"Chưa kết nối được nguồn tiện ích. Kiểm tra Internet rồi thử lại.";
            state.setText(message);results.removeAllViews();
        }});}});
    }
    private void renderResults(){
        results.removeAllViews();if(result==null)return;
        List<Poi> ordered=new ArrayList<>(result.items);if(sortCosts)ordered.sort((a,b)->{Outcome x=detours.get(a.id),y=detours.get(b.id);boolean xc=x!=null&&x.cost!=null,yc=y!=null&&y.cost!=null;if(xc!=yc)return xc?-1:1;if(xc){int order=Double.compare(x.cost.extraSeconds,y.cost.extraSeconds);if(order!=0)return order;order=Double.compare(x.cost.extraMeters,y.cost.extraMeters);if(order!=0)return order;}return Integer.compare(result.items.indexOf(a),result.items.indexOf(b));});
        for(Poi poi:ordered){
            int number=result.items.indexOf(poi)+1;TextView row=label(number+". "+poi.point.title()+"\n"+distanceText(poi)+"\n"+costText(poi),14);row.setPadding(dp(8),dp(12),dp(8),dp(12));row.setMaxLines(5);row.setContentDescription("Tiện ích "+poi.point.title());row.setOnClickListener(v->showDetails(poi));results.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private String distanceText(Poi poi){return poi.type()+" · "+(area!=null&&area.alongRoute?"phía trước ~"+JourneyPanel.distance(poi.ahead)+", cách tuyến ~"+JourneyPanel.distance(poi.distance):"cách đích ~"+JourneyPanel.distance(poi.distance))+" (ước tính)";}
    private void showDetails(Poi poi){
        if(context==null||!context.matches(trip.snapshot())){toast("Hành trình đã đổi. Tìm lại tiện ích.");return;}
        if(detailsDialog!=null)detailsDialog.dismiss();detailPoi=poi;
        detailCalculate=label("Tính đường ghé điểm này",14);detailCalculate.setTextColor(0xff299ac5);detailCalculate.setGravity(Gravity.CENTER);detailCalculate.setMinHeight(dp(48));detailCalculate.setOnClickListener(v->{if(costRequest!=null)cancelCost();else comparePoints(Collections.singletonList(poi));});
        detailsDialog=new AlertDialog.Builder(activity).setTitle(poi.point.title()).setMessage(detailText(poi)).setView(detailCalculate)
            .setPositiveButton("Thêm điểm dừng",(d,w)->{if(context!=null&&context.matches(trip.snapshot())){if(dialog!=null)dialog.dismiss();trip.addPoiStop(poi);}else toast("Hành trình đã đổi. Tìm lại tiện ích.");})
            .setNeutralButton("Xem vị trí",(d,w)->{if(dialog!=null)dialog.dismiss();focus(poi);})
            .setNegativeButton("Đi đến đây",(d,w)->{
                detailsDialog=new AlertDialog.Builder(activity).setTitle("Đổi điểm đến?").setMessage("Thay hành trình hiện tại bằng tuyến đến "+poi.point.title()+"?")
                    .setPositiveButton("Đổi điểm đến",(confirm,which)->{if(dialog!=null)dialog.dismiss();trip.goToPoi(poi);}).setNegativeButton("Giữ hành trình",null).show();
            }).show();
    }
    private String costText(Poi poi){
        if(costLoading.contains(poi.id))return "Đang tính đường ghé…";
        Outcome value=detours.get(poi.id);if(value==null)return "Chưa tính km/phút ghé thêm";
        if(value.cost==null)return "Chưa tính được đường ghé · Thử lại ở chi tiết";
        return "Chênh lệch khi ghé: "+value.cost.summary();
    }
    private String detailText(Poi poi){
        String text=distanceText(poi)+"\n\n"+poi.details()+(poi.point.address.isEmpty()?"":"\n"+poi.point.address);
        Outcome outcome=detours.get(poi.id);text+="\n\n"+costText(poi);
        if(outcome!=null&&outcome.cost!=null){DetourCost cost=outcome.cost;text+="\nKhông ghé: "+JourneyPanel.distance(cost.direct.meters)+" · "+DetourCost.totalDuration(cost.direct.seconds)+"\nQua điểm này: "+JourneyPanel.distance(cost.via.meters)+" · "+DetourCost.totalDuration(cost.via.seconds);}
        else if(outcome!=null)text+="\n"+outcome.error;
        if(costScope!=null)text+="\n"+scopeLabel(costScope);
        return text+"\nGiữ các điểm dừng còn lại. So với tuyến tính lại, có thể khác tuyến đang chọn. Chưa gồm thời gian dừng/đổ xăng/đỗ xe, chưa có giao thông trực tiếp.\n\n© OpenStreetMap · Dữ liệu có thể thiếu hoặc đã thay đổi.";
    }
    private String scopeLabel(CostScope scope){return scope.source.originSource+" lúc "+new SimpleDateFormat("HH:mm:ss",new Locale("vi","VN")).format(new Date(scope.epoch))+" · "+(scope.source.targets.size()-1)+" điểm dừng trước đích";}
    private boolean validScope(CostScope scope){Snapshot now=trip.snapshot();long age=SystemClock.elapsedRealtime()-scope.started;
        return active&&!destroyed&&scope.source.matches(now)&&now.origin!=null&&scope.source.originSource.equals(now.originSource)&&(!now.navigating||now.gpsReady)&&NavPoint.distance(scope.source.origin,now.origin)<=300&&age>=0&&age<=120000&&scope.endpoint.equals(routes.routeEndpoint());}
    private void compareBatch(){
        if(costRequest!=null){cancelCost();return;}if(result==null||result.items.isEmpty()){toast("Tìm tiện ích trước khi so sánh");return;}
        List<Poi> points=new ArrayList<>();for(Poi poi:result.items)if(!detours.containsKey(poi.id)&&points.size()<3)points.add(poi);
        if(points.isEmpty())for(Poi poi:result.items){Outcome value=detours.get(poi.id);if(value!=null&&value.cost==null&&points.size()<3)points.add(poi);}
        if(points.isEmpty()){resetCosts("");points.addAll(result.items.subList(0,Math.min(3,result.items.size())));}comparePoints(points);
    }
    private void comparePoints(List<Poi> points){
        if(destroyed||!active||context==null||!context.matches(trip.snapshot())){toast("Hành trình đã đổi. Tìm lại tiện ích.");return;}
        if(costRequest!=null)cancelCost();Snapshot now=trip.snapshot();
        if(now.busy){toast("Chờ tính xong tuyến hiện tại");return;}
        if(now.origin==null||now.targets.isEmpty()||(now.navigating&&!now.gpsReady)){toast("Bật GPS hoặc chọn điểm xuất phát để tính đường ghé");return;}
        if(now.targets.size()>6){toast("Hành trình có quá nhiều điểm dừng để so sánh");return;}
        if(costScope==null||!validScope(costScope)){resetCosts("");costScope=new CostScope(now,routes.routeEndpoint());}
        final CostScope scope=costScope;final int token=++costGeneration;final MapDataClient.Request task=new MapDataClient.Request();costRequest=task;
        final List<Poi> selectedPoints=new ArrayList<>(points.subList(0,Math.min(3,points.size())));
        for(Poi poi:selectedPoints){costLoading.add(poi.id);detours.remove(poi.id);}updateCostUi();renderResults();
        final RouteCost prior=scope.direct;
        worker.execute(()->{try{
            List<NavPoint> directStops=new ArrayList<>();directStops.add(scope.source.origin);directStops.addAll(scope.source.targets);
            RouteCost direct=prior==null?routes.measure(directStops,task):prior;main.post(()->{if(acceptCost(scope,token,task)){scope.direct=direct;updateCostUi();}});
            for(Poi poi:selectedPoints){task.check();try{
                List<NavPoint> viaStops=new ArrayList<>();viaStops.add(scope.source.origin);viaStops.add(poi.point);viaStops.addAll(scope.source.targets);
                DetourCost cost=new DetourCost(direct,routes.measure(viaStops,task));main.post(()->{if(acceptCost(scope,token,task)){detours.put(poi.id,new Outcome(cost,""));costLoading.remove(poi.id);renderResults();updateCostUi();}});
            }catch(Exception error){if(task.cancelled())throw error;String message=costError(error);main.post(()->{if(acceptCost(scope,token,task)){detours.put(poi.id,new Outcome(null,message));costLoading.remove(poi.id);renderResults();updateCostUi();}});}}
            main.post(()->{if(acceptCost(scope,token,task)){costRequest=null;costLoading.clear();updateCostUi();renderResults();}});
        }catch(Exception error){main.post(()->{if(acceptCost(scope,token,task)){costRequest=null;costLoading.clear();for(Poi poi:selectedPoints)detours.put(poi.id,new Outcome(null,"Chưa tính được tuyến so sánh: "+costError(error)));updateCostUi();if(costState!=null)costState.setText("Chưa tính được tuyến so sánh: "+costError(error));renderResults();}});}});
    }
    private boolean acceptCost(CostScope scope,int token,MapDataClient.Request task){
        if(destroyed||!active||task.cancelled()||token!=costGeneration||costScope!=scope)return false;
        if(!validScope(scope)){resetCosts("Vị trí/hành trình đã đổi. Bấm So sánh lại.");return false;}return true;
    }
    private void updateCostUi(){
        if(compare!=null)compare.setText(costRequest!=null?"Hủy tính tiếp":detours.isEmpty()?"So sánh 3 điểm":result!=null&&detours.size()<result.items.size()?"Tính thêm 3 điểm":"So sánh lại / thử lỗi");
        int ready=0,failed=0;for(Outcome value:detours.values())if(value.cost!=null)ready++;else failed++;
        if(costState!=null&&costScope!=null)costState.setText(scopeLabel(costScope)+"\n"+ready+" điểm có ước tính"+(failed>0?" · "+failed+" chưa tính được":"")+(costRequest!=null?" · Đang tính…":""));
        if(detailCalculate!=null)detailCalculate.setText(costRequest!=null?"Hủy tính tiếp":"Tính lại đường ghé điểm này");
        if(detailsDialog!=null&&detailsDialog.isShowing()&&detailPoi!=null)detailsDialog.setMessage(detailText(detailPoi));
    }
    private void cancelCost(){costGeneration++;if(costRequest!=null)costRequest.cancel();costRequest=null;costLoading.clear();updateCostUi();}
    private void resetCosts(String message){cancelCost();costScope=null;detours.clear();costLoading.clear();if(costState!=null)costState.setText(message.isEmpty()?"Bấm So sánh để tính km/phút lái tăng thêm":message);updateCostUi();if(results!=null)renderResults();}
    private static String costError(Exception error){if(error instanceof IllegalArgumentException&&error.getMessage()!=null)return error.getMessage();if(error instanceof java.io.IOException&&error.getMessage()!=null&&!(error instanceof java.net.SocketException)&&!(error instanceof java.net.UnknownHostException)&&!(error instanceof java.net.SocketTimeoutException)&&!(error instanceof javax.net.ssl.SSLException))return error.getMessage();return "Kiểm tra mạng hoặc chọn gần cổng vào rồi thử lại.";}
    private static final class Outcome {final DetourCost cost;final String error;Outcome(DetourCost c,String e){cost=c;error=e;}}
    private static final class CostScope {final Snapshot source;final String endpoint;final long started=SystemClock.elapsedRealtime(),epoch=System.currentTimeMillis();RouteCost direct;CostScope(Snapshot source,String endpoint){this.source=source;this.endpoint=endpoint;}}
    public void contextChanged(){if(costScope!=null&&!validScope(costScope))resetCosts("Vị trí/hành trình đã đổi hoặc quá2 phút. Bấm So sánh lại.");if(request!=null&&pendingContext!=null&&!pendingContext.matches(trip.snapshot())){cancel();if(state!=null)state.setText("Hành trình đã đổi. Bấm Tìm để cập nhật.");}if(context!=null&&!context.matches(trip.snapshot())){cancel();result=null;context=null;clearMarkers();if(state!=null&&dialog!=null&&dialog.isShowing()){results.removeAllViews();state.setText("Hành trình đã đổi. Bấm Tìm để cập nhật.");}}}
    public void styleLoaded(){draw();}
    private void draw(){
        MapLibreMap map=host.renderer();if(map==null||map.getStyle()==null||!map.getStyle().isFullyLoaded())return;
        clearMarkers();if(result==null||context==null||!context.matches(trip.snapshot()))return;
        for(int i=0;i<result.items.size();i++){
            Poi poi=result.items.get(i);
            Marker marker=map.addMarker(new MarkerOptions().position(new LatLng(poi.point.latitude,poi.point.longitude)).title(poi.point.title()).icon(icon(poi.category,i+1)));markers.add(marker);markerItems.put(marker.getId(),poi);
        }
        map.setOnMarkerClickListener(marker->{Poi poi=markerItems.get(marker.getId());if(poi==null)return false;showDetails(poi);return true;});
    }
    private Icon icon(String category,int number){
        String key=category+number;Icon icon=icons.get(key);if(icon!=null)return icon;
        Bitmap bitmap=Bitmap.createBitmap(dp(32),dp(36),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);Paint paint=new Paint(3);paint.setColor(category.equals("fuel")?0xffdf8a2f:0xff267dc4);canvas.drawCircle(dp(16),dp(16),dp(14),paint);
        paint.setColor(0xffffffff);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));canvas.drawCircle(dp(16),dp(16),dp(14),paint);paint.setStyle(Paint.Style.FILL);paint.setTextSize(dp(14));paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.CENTER);canvas.drawText(Integer.toString(number),dp(16),dp(21),paint);
        icon=IconFactory.getInstance(activity).fromBitmap(bitmap);icons.put(key,icon);return icon;
    }
    private void focus(Poi poi){host.follow(false);MapLibreMap map=host.renderer();if(map!=null)map.easeCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(poi.point.latitude,poi.point.longitude),17),650);}
    private void showOverview(){
        if(result==null||result.items.isEmpty())return;host.follow(false);MapLibreMap map=host.renderer();if(map==null)return;
        if(result.items.size()==1){focus(result.items.get(0));return;}
        List<LatLng> points=new ArrayList<>();for(Poi poi:result.items)points.add(new LatLng(poi.point.latitude,poi.point.longitude));
        try{map.easeCamera(CameraUpdateFactory.newLatLngBounds(new LatLngBounds.Builder().includes(points).build(),dp(90)),650);}catch(RuntimeException ignored){}
    }
    private void clearMarkers(){MapLibreMap map=host.renderer();if(map!=null)for(Marker marker:markers)map.removeMarker(marker);markers.clear();markerItems.clear();}
    private void resetSubmit(){if(submit!=null){submit.setText("Tìm");submit.setOnClickListener(v->search());}}
    private void cancel(){generation++;if(request!=null)request.cancel();request=null;pendingContext=null;resetSubmit();cancelCost();}
    public void resume(){active=true;}
    public void pause(){active=false;cancel();resetCosts("");if(dialog!=null)dialog.dismiss();if(detailsDialog!=null)detailsDialog.dismiss();}
    public void destroy(){pause();destroyed=true;clearMarkers();worker.shutdownNow();main.removeCallbacksAndMessages(null);}
    public void applyTheme(boolean value){light=activity.getSharedPreferences("tx8_home",0).getBoolean("light_theme",true);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(activity);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView label(String text,int size){TextView v=new TextView(activity);v.setText(text);v.setTextSize(size);v.setTextColor(light?0xff233340:0xffe5eef5);return v;}
    private TextView action(LinearLayout row,String text,Runnable run){TextView v=label(text,13);v.setGravity(Gravity.CENTER);v.setOnClickListener(w->{if(run!=null)run.run();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);p.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(v,p);return v;}
    private void selected(TextView v,boolean yes){GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(10));bg.setColor(yes?(light?0xffd6ebf6:0xff25495e):(light?0xffedf1f5:0xff22313d));v.setBackground(bg);v.setSelected(yes);}
    private int dp(float n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private void toast(String text){Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}
}
