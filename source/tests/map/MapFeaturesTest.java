package vn.tx8.tests;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.offline.OfflineManager;
import org.maplibre.android.offline.OfflineRegion;
import org.maplibre.android.offline.OfflineRegionStatus;
import vn.tx8.map.MapDataClient;
import vn.tx8.map.NativeMapPane;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RouteCost;
import vn.tx8.map.core.RoutePlan;
import vn.tx8.map.core.RouteProgress;

/** Uses public map data and one user-initiated offline pack on the isolated Android emulator. */
public final class MapFeaturesTest extends Instrumentation {
    private int checks;
    private Activity activity;
    private NativeMapPane pane;
    private MapLibreMap map;
    private OfflineRegion downloaded;
    private OfflineManager manager;

    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        MapDataClient client=new MapDataClient(getTargetContext());
        boolean oldTolls=client.avoidTolls(),oldMotorways=client.avoidMotorways();
        try{
            junctionData();
            NavPoint origin=new NavPoint(10.7724,106.6980,"Chợ Bến Thành","");
            NavPoint end=new NavPoint(10.9478,107.1659,"Dầu Giây","");
            client.setRoadOptions(true,true);
            List<RoutePlan> choices=client.routes(origin,end,true,new MapDataClient.Request());
            expect(!choices.isEmpty()&&choices.get(0).meters>65000&&choices.get(0).steps.size()>6,"Valhalla returns a real Dầu Giây route with both exclusions");
            expect(choices.stream().flatMap(plan->plan.steps.stream()).noneMatch(step->step.road.contains("Đường cao tốc Thành phố Hồ Chí Minh - Long Thành - Dầu Giây")),"restricted alternatives do not take the named expressway");
            RouteCost measured=client.measure(Arrays.asList(origin,end),new MapDataClient.Request());
            expect(measured.meters>65000&&Math.abs(measured.meters-choices.get(0).meters)<500,"detour baseline uses the same routing options and provider");
            client.setRoadOptions(false,false);
            expect(!client.avoidTolls()&&!client.avoidMotorways(),"normal route mode restores OSRM");

            activity=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(),"vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            pane=(NativeMapPane)field(field(activity,"mapHost"),"nativeMap");
            await(()->bool(pane,"styleReady"),35000,"map style ready");
            map=(MapLibreMap)field(pane,"map");
            offlinePack();
            trafficSetup();
            result.putString("stream","FEATURES_PASS "+checks+" checks; lanes, exits, route preferences, downloaded vector tiles, traffic setup\n");
        }catch(Throwable error){
            android.util.Log.e("MGFeaturesTest","FAILED",error);code=1;
            result.putString("stream","FEATURES_FAIL after "+checks+" checks: "+error+"\n");
        }finally{
            client.setRoadOptions(oldTolls,oldMotorways);
            if(pane!=null)ui(()->MapLibre.setConnected(null));
            if(downloaded!=null)ui(()->downloaded.delete(new OfflineRegion.OfflineRegionDeleteCallback(){
                @Override public void onDelete(){}
                @Override public void onError(String error){android.util.Log.w("MGFeaturesTest","Offline fixture cleanup: "+error);}
            }));
        }
        finish(code,result);
    }

    private void junctionData()throws Exception{
        JSONObject root=new JSONObject(asset("osrm-saigon.json"));
        JSONArray steps=root.getJSONArray("routes").getJSONObject(0).getJSONArray("legs").getJSONObject(0).getJSONArray("steps");
        JSONObject turn=steps.getJSONObject(1);
        turn.put("exits","CT.29-4").put("destinations","Dầu Giây");
        turn.getJSONObject("maneuver").put("type","off ramp");
        turn.getJSONArray("intersections").getJSONObject(0).put("lanes",new JSONArray()
                .put(new JSONObject().put("valid",false)).put(new JSONObject().put("valid",true)).put(new JSONObject().put("valid",true)));
        JSONObject next=new JSONObject(turn.toString());
        next.getJSONObject("maneuver").put("type","roundabout").put("exit",3);
        turn.put("distance",10);next.put("distance",12.4);
        JSONObject arrive=steps.getJSONObject(2);steps.put(2,next).put(3,arrive);
        RoutePlan plan=MapDataClient.parseRoute(root.toString());
        expect(plan.steps.get(1).instruction().contains("Ra lối CT.29-4")&&plan.steps.get(1).instruction().contains("Dầu Giây"),"highway exit uses sign and exit code");
        expect(plan.steps.get(1).lanes().equals("Làn 2, 3 / 3 (từ trái)"),"lane guidance follows valid junction lane order");
        expect(plan.steps.get(2).instruction().contains("ra lối 3"),"roundabout guidance uses numbered exit");
        RouteProgress progress=new RouteProgress(plan);
        expect(progress.update(plan.points.get(0),8).then==plan.steps.get(2),"second close maneuver is available");
        expect(plan.steps.get(0).lanes().isEmpty(),"steps without lane metadata do not invent lanes");
    }

    private void offlinePack(){
        final AtomicReference<OfflineManager> offlineManager=new AtomicReference<>();
        ui(()->offlineManager.set(OfflineManager.getInstance(getTargetContext())));
        manager=offlineManager.get();
        Set<Long> initial=new HashSet<>();
        for(OfflineRegion region:regions())initial.add(region.getId());
        ui(()->map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(10.7769,106.7009),13)));
        Object offline=field(pane,"offlineMaps");
        ui(()->call(pane,"showOfflineMaps",new Class<?>[]{RoutePlan.class},new Object[]{null}));
        AlertDialog chooser=(AlertDialog)field(offline,"dialog");
        ui(()->chooser.getListView().performItemClick(chooser.getListView().getChildAt(0),0,0));
        AlertDialog confirm=(AlertDialog)field(offline,"dialog");
        ui(()->confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        await(()->field(offline,"active")!=null,15000,"download starts after confirmation");
        await(()->field(offline,"active")==null,125000,"download finishes");
        for(OfflineRegion region:regions())if(!initial.contains(region.getId()))downloaded=region;
        expect(downloaded!=null,"region is stored by MapLibre");
        AtomicReference<OfflineRegionStatus> ready=new AtomicReference<>();
        ui(()->downloaded.getStatus(new OfflineRegion.OfflineRegionStatusCallback(){
            @Override public void onStatus(OfflineRegionStatus status){ready.set(status);}
            @Override public void onError(String error){android.util.Log.w("MGFeaturesTest",error);}
        }));
        await(()->ready.get()!=null,10000,"download status is readable");
        expect(ready.get().isComplete()&&ready.get().getCompletedTileCount()>0,"real vector tiles and style saved");
        AtomicReference<Boolean> cleared=new AtomicReference<>();
        ui(()->manager.clearAmbientCache(new OfflineManager.FileSourceCallback(){
            @Override public void onSuccess(){cleared.set(true);}
            @Override public void onError(String error){cleared.set(false);}
        }));
        await(()->Boolean.TRUE.equals(cleared.get()),12000,"ambient cache cleared without deleting offline pack");
        ui(()->{MapLibre.setConnected(false);pane.retry();map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(10.778,106.702),13));});
        await(()->bool(pane,"styleReady"),20000,"saved style loads with MapLibre disconnected");
        await(()->features()>20,20000,"actual roads and buildings render from offline pack");
        ui(()->MapLibre.setConnected(null));
    }

    private void trafficSetup()throws Exception{
        Class<?> layer=Class.forName("vn.tx8.map.TrafficLayer");
        Method template=layer.getDeclaredMethod("template",String.class,boolean.class);template.setAccessible(true);
        String flow=(String)template.invoke(null,"flow",false),incidents=(String)template.invoke(null,"incidents",true);
        expect(flow.contains("/flow/raster/tile/{z}/{x}/{y}")&&incidents.contains("/incidents/raster/tile/{z}/{x}/{y}"),"TomTom layer uses both documented tile endpoints");
        expect(!flow.contains("key=")&&!incidents.contains("key="),"credentials are excluded from tile URLs");
        Object traffic=field(field(pane,"journey"),"traffic");
        expect(!(Boolean)call(traffic,"enabled",new Class<?>[0]),"traffic stays off without a key");
        ui(()->call(traffic,"show",new Class<?>[0]));
        AlertDialog status=(AlertDialog)field(traffic,"dialog");
        expect(status.isShowing()&&status.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString().equals("API key"),"traffic screen exposes user key setup");
        ui(status::dismiss);
    }

    private OfflineRegion[] regions(){
        AtomicReference<OfflineRegion[]> found=new AtomicReference<>();
        ui(()->manager.listOfflineRegions(new OfflineManager.ListOfflineRegionsCallback(){
            @Override public void onList(OfflineRegion[] list){found.set(list==null?new OfflineRegion[0]:list);}
            @Override public void onError(String error){android.util.Log.w("MGFeaturesTest",error);}
        }));
        await(()->found.get()!=null,10000,"offline library is accessible");return found.get();
    }
    private int features(){final int[] found={0};ui(()->found[0]=map.queryRenderedFeatures(new RectF(0,0,pane.getWidth(),pane.getHeight())).size());return found[0];}
    private String asset(String file)throws Exception{
        try(InputStream in=getContext().getAssets().open(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);return out.toString("UTF-8");
        }
    }
    private Object field(Object target,String name){try{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(Exception error){throw new RuntimeException(error);}}
    private boolean bool(Object target,String name){return (Boolean)field(target,name);}
    private Object call(Object target,String name,Class<?>[] types,Object...args){try{Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(target,args);}catch(Exception error){throw new RuntimeException(error);}}
    private interface Condition{boolean ok();}
    private void await(Condition c,long timeout,String message){long end=SystemClock.uptimeMillis()+timeout;while(SystemClock.uptimeMillis()<end){if(c.ok()){checks++;return;}SystemClock.sleep(150);}throw new AssertionError(message);}
    private void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private void ui(Runnable run){runOnMainSync(run);waitForIdleSync();}
}
