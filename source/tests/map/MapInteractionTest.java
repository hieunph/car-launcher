package vn.tx8.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.location.Location;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import vn.tx8.map.HomeMapHost;
import vn.tx8.map.NativeMapPane;

/** Runs only in the hidden Android 10 lab; synthetic location stays inside this test. */
public final class MapInteractionTest extends Instrumentation {
    private Activity activity;
    private HomeMapHost host;
    private NativeMapPane pane;
    private MapLibreMap map;
    private volatile boolean rendered;
    private int checks;
    private Map<String,?> oldMap;
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        SharedPreferences prefs = getTargetContext().getSharedPreferences("tx8_map", 0);
        oldMap = new HashMap<>(prefs.getAll());
        prefs.edit().putBoolean("course_up",true).putString("map_theme","home").commit();
        CameraPosition original = null; int exitCode = 0;
        boolean originalLight = getTargetContext().getSharedPreferences("tx8_home",0).getBoolean("light_theme",true);
        try {
            activity = startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(), "vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync(); host = (HomeMapHost)field(activity,"mapHost"); pane = (NativeMapPane)field(host,"nativeMap");
            homeTheme(true);
            expect(field(host,"media") == null,"no embedded application or virtual-display bridge created for map");
            expect(vn.tx8.embed.BridgeConnection.service == null,"map runs with ADB companion stopped");
            expect(!hasWebView(host),"native map tree contains no WebView");
            expect(!((View)field(pane,"overview")).isShown(),"overview control stays hidden before calculating a route");
            verifyCompactMedia();
            await(() -> bool(pane,"styleReady"),30000,"initial online style loaded");
            map = (MapLibreMap)field(pane,"map"); original = camera();
            ui(() -> ((org.maplibre.android.maps.MapView)field(pane,"view")).addOnDidFinishRenderingFrameListener((complete,encoding,rendering) -> rendered=true));
            expect(!bool(pane,"mapFailed"),"style loaded without resource error");
            expect(map.getUiSettings().isAttributionEnabled(),"data attribution remains enabled");
            TextView attribution = (TextView)field(pane,"attribution");
            expect(attribution.isShown() && attribution.getText().toString().contains("© OpenStreetMap"),"OpenStreetMap attribution is visible");
            ui(() -> map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(10.9353,107.1652),14)));
            await(() -> features("road_motorway", "road_motorway_link") > 0,30000,"motorway tiles render near Dầu Giây");
            expect(((TextView)field(pane,"status")).getText().toString().contains("Bật vị trí"),"missing location permission explained without fake position");
            rendered=false;ui(() -> map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder().target(new LatLng(10.7769,106.7009)).zoom(16).build())));
            await(() -> features() > 30,30000,"real vector tiles render city detail");
            await(() -> rendered,30000,"light map draws a frame with vector tiles");pause(1200);
            save("Map-sang.png");
            double z = camera().zoom; click("Phóng to bản đồ"); pause(900);
            expect(camera().zoom > z + .8,"zoom control changes native camera"); click("Thu nhỏ bản đồ");pause(900);
            expect(Math.abs(camera().zoom-z)<.1,"zoom out restores camera scale");
            ui(() -> map.moveCamera(CameraUpdateFactory.bearingTo(80)));click("Chuyển hướng Bắc hoặc hướng xe");pause(900);
            await(() -> Math.min(camera().bearing,360-camera().bearing)<1,5000,"north control resets bearing");
            CameraPosition before = camera(); homeTheme(false);
            await(() -> bool(pane,"styleReady") && ((String)field(pane,"styleUrl")).endsWith("/dark"),30000,"dark style loaded");
            expect(camera().target.distanceTo(before.target)<1&&Math.abs(camera().zoom-before.zoom)<.01,"theme keeps camera position and zoom");
            await(() -> features()>30,30000,"dark vector tiles render");
            await(() -> rendered,30000,"dark map draws a frame with vector tiles");pause(1200);save("Map-toi.png");
            // Long press is dispatched as real touch events to the renderer.
            View mapView=(View)field(pane,"view");touch(mapView, .45f,.5f,850);pause(600);
            expect(field(pane,"pinnedPoint")!=null,"long press creates a coordinate pin");
            expect(((TextView)field(pane,"destination")).getVisibility()==View.VISIBLE,"pin information is visible");
            shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_FINE_LOCATION");
            shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_COARSE_LOCATION");
            ui(() -> pane.permissionResult());pause(400);
            expect(bool(pane,"listening"),"Android location listener starts after permission");
            ui(() -> {try{java.lang.reflect.Method stop=NativeMapPane.class.getDeclaredMethod("stopLocations");stop.setAccessible(true);stop.invoke(pane);}catch(Exception e){throw new RuntimeException(e);}});pause(300);
            Location good = location(10.7769,106.7009,8,0);
            ui(() -> pane.onLocationChanged(good));pause(1000);
            expect(field(pane,"fix")!=null,"fresh location accepted");
            expect(bool(pane,"following"),"locate enables vehicle following");
            await(() -> camera().target.distanceTo(new LatLng(10.7769,106.7009))<3,5000,"camera follows received position");
            expect(map.getLocationComponent().isLocationComponentEnabled(),"native location puck enabled only with valid fix");
            String text=((TextView)field(pane,"destination")).getText().toString();
            expect(text.contains("đường thẳng"),"pin distance explicitly is not a road route");
            Location accepted=(Location)field(pane,"fix");
            for(Location bad:new Location[]{location(11,107,5,180000),location(11,107,6000,0),location(Double.NaN,107,5,0),location(11,107,5,-10000)}) {
                ui(() -> pane.onLocationChanged(bad));expect(field(pane,"fix")==accepted,"stale/poor/invalid/future location rejected");
            }
            drag(mapView);pause(800);expect(!bool(pane,"following"),"manual map drag releases vehicle follow");
            click("Về vị trí hiện tại");pause(1000);expect(bool(pane,"following"),"locate button resumes following");
            save("Map-GPS-va-ghim.png");
            CameraPosition saved=camera(); ui(() -> {host.pause();host.stop();host.start();host.resume();});pause(800);
            expect(bool(pane,"resumed")&&bool(pane,"started")&&bool(pane,"listening"),"renderer and location restart after pause/stop");
            expect(Math.abs(camera().zoom-saved.zoom)<.1,"lifecycle transition preserves zoom");
            ui(() -> {host.pause();host.stop();});
            expect(!bool(pane,"listening")&&!bool(pane,"resumed")&&!bool(pane,"started"),"location and renderer stop in background");
            ui(() -> {host.start();host.resume();host.lowMemory();});
            homeTheme(true); await(() -> bool(pane,"styleReady"),30000,"light style restored after location activation");
            expect(map.getLocationComponent().isLocationComponentEnabled(),"location puck survives style change");
            ui(() -> host.saveState(new Bundle()));expect(prefs.contains("latitude")&&prefs.contains("zoom"),"camera persisted for next launch");
            ui(() -> {try{Field following=NativeMapPane.class.getDeclaredField("following");following.setAccessible(true);following.setBoolean(pane,false);map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder().target(new LatLng(10.7769,106.7009)).zoom(16).build()));}catch(Exception e){throw new RuntimeException(e);}});pause(500);
            homeTheme(true);pause(1200);
            expect(field(activity,"mapHost")==host,"Home rebuild reuses the same renderer");
            expect(bool(pane,"resumed")&&pane.isShown(),"native map remains active after Home rebuild");
            await(() -> features()>30,15000,"tiles render after Home rebuild");
            ui(() -> map.setStyle("https://map-renderer-test.invalid/style.json"));
            await(() -> bool(pane,"mapFailed"),20000,"failed network resource produces retry state");
            expect(((TextView)field(pane,"status")).getText().toString().contains("Chạm thử lại"),"map failure has an actionable retry message");
            ui(() -> ((View)field(pane,"status")).performClick());
            await(() -> bool(pane,"styleReady")&&!bool(pane,"mapFailed"),30000,"retry restores the provider style");
            await(() -> features()>30,20000,"real tiles render again after retry");
            result.putString("stream","MAP_PASS "+checks+" checks; native renderer, real tiles, location, gestures, themes, lifecycle\n");
        } catch(Throwable error) {
            android.util.Log.e("MGMapTest","FAILED",error);result.putString("stream","MAP_FAIL after "+checks+" checks: "+error+"\n");exitCode = 1;
            try {if(map!=null)android.util.Log.e("MGMapTest","camera="+camera()+" features="+features()+" ready="+bool(pane,"styleReady"));save("Map-test-failure.png");}catch(Throwable ignored){}
        } finally {
            if (pane!=null) {
                final CameraPosition restore=original;
                try {homeTheme(originalLight);ui(()->{try{Field f=NativeMapPane.class.getDeclaredField("fix");f.setAccessible(true);f.set(pane,null);if(restore!=null)map.moveCamera(CameraUpdateFactory.newCameraPosition(restore));}catch(Exception error){throw new RuntimeException(error);}});}catch(Throwable ignored){}
            }
            SharedPreferences.Editor e=prefs.edit().clear();for(Map.Entry<String,?> item:oldMap.entrySet()){
                Object v=item.getValue();String k=item.getKey();if(v instanceof Long)e.putLong(k,(Long)v);else if(v instanceof Float)e.putFloat(k,(Float)v);else if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else if(v instanceof String)e.putString(k,(String)v);else if(v instanceof Integer)e.putInt(k,(Integer)v);
            }e.commit();
        }
        finish(exitCode,result);
    }
    private void verifyCompactMedia(){
        Object panel=field(activity,"mediaPanel");
        View controls=(View)field(panel,"controls"),play=(View)field(panel,"play"),next=(View)field(panel,"next"),previous=(View)field(panel,"previous");
        expect(!controls.isShown(),"no playback controls before a media session is available");
        ui(()->{
            try{
                Class<?> type=panel.getClass();
                Field pkg=type.getDeclaredField("bridgePackage"),state=type.getDeclaredField("bridgeState");
                pkg.setAccessible(true);state.setAccessible(true);
                java.lang.reflect.Method render=type.getDeclaredMethod("render");render.setAccessible(true);
                Object savedPkg=pkg.get(panel),savedState=state.get(panel);
                try{
                    pkg.set(panel,"com.google.android.apps.youtube.music");
                    state.set(panel,new android.media.session.PlaybackState.Builder()
                            .setState(android.media.session.PlaybackState.STATE_PAUSED,0,0)
                            .setActions(android.media.session.PlaybackState.ACTION_PLAY|android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT).build());
                    render.invoke(panel);
                    expect(controls.isShown()&&play.isShown()&&next.isShown()&&!previous.isShown(),"only supported playback controls are shown");
                }finally{pkg.set(panel,savedPkg);state.set(panel,savedState);render.invoke(panel);}
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        expect(!controls.isShown(),"controls disappear again when media session is gone");
    }
    private Location location(double lat,double lon,float accuracy,long age){Location l=new Location("test-fixture");l.setLatitude(lat);l.setLongitude(lon);l.setAccuracy(accuracy);l.setTime(System.currentTimeMillis()-age);l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos()-age*1000000);return l;}
    private void homeTheme(boolean light){rendered=false;ui(()->{getTargetContext().getSharedPreferences("tx8_home",0).edit().putBoolean("light_theme",light).commit();try{java.lang.reflect.Method build=activity.getClass().getDeclaredMethod("buildHome");build.setAccessible(true);build.invoke(activity);}catch(Exception e){throw new RuntimeException(e);}});}
    private int features(String... layers){final int[] n={0};ui(()->n[0]=map.queryRenderedFeatures(new RectF(0,0,pane.getWidth(),pane.getHeight()), layers).size());return n[0];}
    private CameraPosition camera(){final CameraPosition[] c={null};ui(()->c[0]=map.getCameraPosition());return c[0];}
    private Object field(Object target,String name){try{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(Exception e){throw new RuntimeException(e);}}
    private boolean bool(Object target,String name){return (Boolean)field(target,name);}
    private boolean hasWebView(View v){if(v instanceof android.webkit.WebView)return true;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(hasWebView(((ViewGroup)v).getChildAt(i)))return true;return false;}
    private void click(String name){final View[] found={null};ui(()->found[0]=find(pane,name));if(found[0]==null)throw new AssertionError("Missing control "+name);ui(()->found[0].performClick());}
    private View find(View root,String name){if(name.equals(root.getContentDescription()))return root;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){View v=find(((ViewGroup)root).getChildAt(i),name);if(v!=null)return v;}return null;}
    private void touch(View v,float x,float y,long hold){long down=SystemClock.uptimeMillis();event(v,down,down,MotionEvent.ACTION_DOWN,x*v.getWidth(),y*v.getHeight());pause(hold);event(v,down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x*v.getWidth(),y*v.getHeight());}
    private void drag(View v){long down=SystemClock.uptimeMillis();float y=v.getHeight()*.6f;event(v,down,down,0,v.getWidth()*.3f,y);for(int i=1;i<=12;i++){pause(20);event(v,down,SystemClock.uptimeMillis(),2,v.getWidth()*(.3f+i*.025f),y);}event(v,down,SystemClock.uptimeMillis(),1,v.getWidth()*.6f,y);}
    private void event(View v,long d,long t,int a,float x,float y){ui(()->{MotionEvent e=MotionEvent.obtain(d,t,a,x,y,0);v.dispatchTouchEvent(e);e.recycle();});}
    private void shell(String cmd){try{android.os.ParcelFileDescriptor p=getUiAutomation().executeShellCommand(cmd);try(java.io.FileInputStream in=new java.io.FileInputStream(p.getFileDescriptor())){byte[] b=new byte[1024];while(in.read(b)!=-1){}}p.close();}catch(Exception e){throw new RuntimeException(e);}}
    private void save(String name){Bitmap b=getUiAutomation().takeScreenshot();if(b==null)throw new AssertionError("No screenshot");try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){b.compress(Bitmap.CompressFormat.PNG,100,out);}catch(Exception e){throw new RuntimeException(e);}finally{b.recycle();}}
    private interface Condition{boolean ok();}
    private void await(Condition c,long timeout,String message){long deadline=SystemClock.uptimeMillis()+timeout;while(SystemClock.uptimeMillis()<deadline){if(c.ok()){checks++;return;}pause(150);}throw new AssertionError(message);}
    private void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private void pause(long ms){SystemClock.sleep(ms);waitForIdleSync();}
    private void ui(Runnable r){runOnMainSync(r);waitForIdleSync();}
}
