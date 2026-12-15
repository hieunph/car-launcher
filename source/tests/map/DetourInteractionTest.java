package vn.tx8.tests;

import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import org.json.*;
import vn.tx8.map.*;
import vn.tx8.map.core.*;

/** Synthetic costs and GPS are confined to emulator-5582 by Test-Map.ps1. */
public final class DetourInteractionTest extends Instrumentation {
    private Activity activity;private NativeMapPane pane;private JourneyPanel journey;private PoiPanel pois;
    private int checks;private final Map<String,Map<String,?>> original=new HashMap<>();
    private static final String ROUTER="https://detour-fixture.invalid/route/v1/driving/",POIS="https://detour-poi.invalid/api/interpreter";
    private boolean delayHome=true;
    @Override public void callActivityOnCreate(Activity target,Bundle state){super.callActivityOnCreate(target,state);if(delayHome&&target.getClass().getName().equals("vn.tx8.home.HomeActivity")){delayHome=false;SystemClock.sleep(6500);}}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle output=new Bundle();int exit=0;
        for(String key:new String[]{"tx8_map","tx8_home","tx8_map_places","tx8_map_services","tx8_map_cache","tx8_poi_cache","tx8_detour_cache"})original.put(key,new HashMap<>(getTargetContext().getSharedPreferences(key,0).getAll()));
        try{
            getTargetContext().getSharedPreferences("tx8_detour_cache",0).edit().clear().commit();getTargetContext().getSharedPreferences("tx8_map",0).edit().remove("map_theme").commit();
            MapDataClient client=new MapDataClient(getTargetContext());client.setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);
            NavPoint a=p(10.7769,106.7009,"Xuất phát"),b=p(10.7722,106.6958,"Đích");List<NavPoint> pair=Arrays.asList(a,b);
            RoutePlan route=MapDataClient.parseRoute(asset("osrm-saigon.json"));NavPoint midpoint=route.points.get(route.points.size()/2);
            RouteCost direct=client.measure(pair,new MapDataClient.Request());RouteCost via=client.measure(Arrays.asList(a,midpoint,b),new MapDataClient.Request());
            expect(direct.meters>0&&direct.seconds>0,"real Android HTTPS returns direct driving cost");
            DetourCost real=new DetourCost(direct,via);expect(Double.isFinite(real.extraMeters)&&Double.isFinite(real.extraSeconds),"real multi-waypoint route can be compared");
            saveCostBody(pair,"osrm-cost-direct.json");saveCostBody(Arrays.asList(a,midpoint,b),"osrm-cost-via.json");
            String url=MapDataClient.costUrl(MapDataClient.OSRM,Arrays.asList(a,midpoint,b));
            expect(url.contains("overview=false")&&url.contains("steps=false")&&url.contains("continue_straight=false"),"lightweight stopped-waypoint request");expect(!url.contains("fallback_speed"),"no straight-line speed fallback is requested");
            expect(MapDataClient.parseCost(costBody(Arrays.asList(a,a),0,0),Arrays.asList(a,a)).seconds==0,"zero totals parse without inventing a minute");
            for(String bad:new String[]{"{}","{\"code\":\"NoRoute\"}","<html>error</html>"})rejectCost(bad,pair);
            JSONObject invalid=new JSONObject(costBody(pair,1000,100));invalid.getJSONArray("routes").getJSONObject(0).getJSONArray("legs").getJSONObject(0).put("duration",0);rejectCost(invalid.toString(),pair);
            invalid=new JSONObject(costBody(pair,1000,100));invalid.getJSONArray("routes").getJSONObject(0).put("distance",3000);rejectCost(invalid.toString(),pair);
            invalid=new JSONObject(costBody(pair,1000,100));invalid.getJSONArray("waypoints").getJSONObject(0).put("location",new JSONArray().put(110).put(15));rejectCost(invalid.toString(),pair);
            invalid=new JSONObject(costBody(pair,1000,100));invalid.getJSONArray("routes").getJSONObject(0).put("legs",new JSONArray());rejectCost(invalid.toString(),pair);
            try{MapDataClient.costUrl(MapDataClient.OSRM,Collections.nCopies(9,a));throw new AssertionError("unbounded waypoint request");}catch(IllegalArgumentException good){checks++;}
            MapDataClient.Request cancel=new MapDataClient.Request();cancel.cancel();try{client.measure(pair,cancel);throw new AssertionError("cancelled metrics accepted");}catch(IOException good){checks++;}
            activity=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(),"vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Object host=field(activity,"mapHost");pane=(NativeMapPane)field(host,"nativeMap");journey=(JourneyPanel)field(pane,"journey");pois=(PoiPanel)field(journey,"poiPanel");await(()->bool(pane,"styleReady"),30000,"native basemap ready");
            shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_FINE_LOCATION");shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_COARSE_LOCATION");ui(()->{pane.permissionResult();call(pane,"stopLocations");});
            client.setEndpoints(MapDataClient.PHOTON,ROUTER);getTargetContext().getSharedPreferences("tx8_map_cache",0).edit().putString("detour-test-preserved","navigation").commit();new PoiDataClient(getTargetContext()).setEndpoint(POIS);
            NavPoint origin=p(10.7769,106.7009,"Điểm xuất phát thử"),end=p(10.7769,106.7109,"Đích cuối giữ lại");
            NavPoint gasA=p(10.7769,106.7059,"Cây xăng A thử"),park=p(10.7775,106.7089,"Bãi đỗ thử"),gasB=p(10.7769,106.7079,"Cây xăng B thử");NavPoint gasC=p(10.7769,106.6979,"Cây xăng C thử");List<NavPoint> points=Arrays.asList(gasA,park,gasB,gasC);
            RoutePlan plan=plan(origin,end);preview(origin,end,plan);seedPois(end,points);openNear();
            expect(field(pois,"costRequest")==null&&costs().isEmpty(),"POI lookup does not automatically request driving comparisons");
            cacheCost(Arrays.asList(origin,end),1200,120);
            cacheCost(Arrays.asList(origin,gasA,end),1300,180);cacheCost(Arrays.asList(origin,park,end),1600,240);cacheCost(Arrays.asList(origin,gasB,end),2200,150);
            compare();await(()->field(pois,"costRequest")==null&&costs().size()==3,8000,"three-point comparison finishes");
            expect(delta("node/1").extraMeters==100&&delta("node/1").extraSeconds==60,"gas A shows exact provider delta");
            expect(delta("node/3").extraSeconds==30&&delta("node/3").extraMeters==1000,"distance and time are independent provider measures");
            expect(field(journey,"route")==plan&&sameSelected(end),"comparison never replaces active route or destination");
            expect(((TextView)field(pois,"costState")).getText().toString().contains("Điểm xuất phát xem trước"),"manual-origin baseline is identified");
            ui(()->((View)field(pois,"sort")).performClick());TextView first=(TextView)((LinearLayout)field(pois,"results")).getChildAt(0);
            expect(first.getText().toString().contains(gasB.title()),"sorting prioritizes additional driving time rather than geometric proximity");
            PoiDataClient.Result found=(PoiDataClient.Result)field(pois,"result");Poi firstPoi=found.items.get(0);ui(()->call(pois,"showDetails",new Class<?>[]{Poi.class},firstPoi));AlertDialog detail=(AlertDialog)field(pois,"detailsDialog");
            expect(contains(detail.getWindow().getDecorView(),"Chưa gồm thời gian dừng")&&contains(detail.getWindow().getDecorView(),"Không ghé:"),"details distinguish driving totals from stop dwell");ui(()->detail.dismiss());pause(500);save("So-sanh-duong-ghe.png");
            expect(!costs().containsKey("node/4"),"one click compares at most three candidates");
            cacheCost(Arrays.asList(origin,gasC,end),3000,300);compare();await(()->field(pois,"costRequest")==null&&costs().size()==4,8000,"calculate more handles remaining candidates");expect(delta("node/4").extraMeters==1800,"additional batch uses same baseline origin and totals");
            // Failed routing stays unknown and is not sorted as a free detour.
            ui(()->call(pois,"resetCosts",new Class<?>[]{String.class},""));cacheCostRaw(Arrays.asList(origin,park,end),"{\"code\":\"NoRoute\"}");compare();await(()->field(pois,"costRequest")==null&&costs().size()==3,8000,"partial comparison handles no-route point");
            expect(field(costs().get("node/2"),"cost")==null,"unroutable candidate has no invented zero-cost value");
            first=(TextView)((LinearLayout)field(pois,"results")).getChildAt(0);expect(!first.getText().toString().contains(park.title()),"unknown cost is not ranked before a computed estimate");
            Poi parkPoi=null;for(Poi candidate:found.items)if(candidate.id.equals("node/2"))parkPoi=candidate;final Poi retryPoi=parkPoi;
            cacheCost(Arrays.asList(origin,park,end),1600,240);ui(()->call(pois,"showDetails",new Class<?>[]{Poi.class},retryPoi));ui(()->((View)field(pois,"detailCalculate")).performClick());await(()->field(pois,"costRequest")==null&&field(costs().get("node/2"),"cost")!=null,8000,"individual candidate retry succeeds");ui(()->((AlertDialog)field(pois,"detailsDialog")).dismiss());
            Object scope=field(pois,"costScope");ui(()->{set(scope,"started",SystemClock.elapsedRealtime()-121000);journey.refresh();});
            expect(costs().isEmpty()&&field(pois,"costScope")==null,"estimates expire after two minutes");expect(field(pois,"costRequest")==null,"expiry does not automatically contact router");
            cacheCostRaw(Arrays.asList(origin,end),"{\"code\":\"NoRoute\"}");compare();await(()->field(pois,"costRequest")==null&&costs().size()==3,8000,"failed baseline is explicit");
            expect(field(costs().get("node/1"),"cost")==null,"failed baseline cannot fabricate point deltas");ui(()->call(pois,"showDetails",new Class<?>[]{Poi.class},retryPoi));expect(contains(((AlertDialog)field(pois,"detailsDialog")).getWindow().getDecorView(),"Chưa tính được tuyến so sánh"),"baseline failure is visible in marker details too");ui(()->((AlertDialog)field(pois,"detailsDialog")).dismiss());cacheCost(Arrays.asList(origin,end),1200,120);
            // Existing stops remain in the exact order for both direct and via requests.
            NavPoint finalEnd=p(10.7769,106.7209,"Đích sau điểm dừng");ui(()->{((List<NavPoint>)field(journey,"remainingStops")).add(finalEnd);journey.refresh();});
            expect(field(pois,"costScope")==null&&costs().isEmpty(),"changing remaining stops invalidates old comparisons");
            PoiPanel.Snapshot snapshot=journey.snapshot();expect(snapshot.targets.size()==2&&snapshot.targets.get(0).title().equals(end.title())&&snapshot.targets.get(1)==finalEnd,"snapshot preserves intermediate and final destination order");
            ui(()->{((List<?>)field(journey,"remainingStops")).clear();journey.refresh();pois.pause();});
            // Active GPS estimates expire when the car moves significantly; no auto recalculation.
            preview(null,end,plan);inject(origin);primary();await(()->NavigationService.running()&&NavigationService.current().reading!=null,8000,"navigation starts for GPS comparison");stopGps();inject(origin);seedPois(end,points);openNear();
            compare();await(()->field(pois,"costRequest")==null&&costs().size()==3,8000,"GPS-based comparison finishes");expect(((TextView)field(pois,"costState")).getText().toString().contains("GPS lúc"),"GPS observation time is shown");
            NavPoint moved=p(origin.latitude,origin.longitude+.004,"Xe đã di chuyển");inject(moved);expect(costs().isEmpty()&&field(pois,"costScope")==null,"moving over300m invalidates prior driving costs");expect(field(pois,"costRequest")==null,"movement does not send automatic routing requests");
            // Waiting at a confirmed stop excludes that completed stop from future comparisons.
            ui(()->NavigationService.end(activity));preview(null,end,plan);NavPoint after=p(10.7769,106.7309,"Đích tiếp theo");ui(()->((List<NavPoint>)field(journey,"remainingStops")).add(after));inject(origin);primary();await(()->NavigationService.running()&&NavigationService.current().reading!=null,8000,"multi-stop guidance starts");stopGps();inject(end);pause(50);inject(end);pause(50);inject(end);
            expect(NavigationService.current().waiting,"stop arrival confirmed");snapshot=journey.snapshot();expect(snapshot.targets.size()==1&&snapshot.targets.get(0).title().equals(after.title()),"completed waiting stop is excluded from baseline");
            ui(()->NavigationService.end(activity));preview(origin,end,plan);seedPois(end,points);openNear();
            // Cancellation and stale responses cannot repopulate a different journey.
            ui(()->{((View)field(pois,"compare")).performClick();call(pois,"cancelCost");});pause(250);expect(field(pois,"costRequest")==null&&costs().isEmpty(),"cancel ignores queued comparison callbacks");
            NavPoint replacement=p(10.78,106.715,"Đích đã đổi");ui(()->{((View)field(pois,"compare")).performClick();call(pane,"pickPlace",new Class<?>[]{NavPoint.class},replacement);});pause(250);
            expect(sameSelected(replacement)&&costs().isEmpty()&&field(pois,"costRequest")==null,"destination change cancels cost batch without overwriting trip");
            expect(getTargetContext().getSharedPreferences("tx8_map_cache",0).getString("detour-test-preserved","").equals("navigation"),"driving-comparison cache does not clear normal navigation cache");
            output.putString("stream","DETOUR_PASS "+checks+" Android checks; live route metrics, validation, deltas, sorting, failure/retry, ordered stops, GPS expiry, cancellation\n");
        }catch(Throwable error){exit=1;android.util.Log.e("MGDetourTest","FAILED",error);output.putString("stream","DETOUR_FAIL after "+checks+" checks: "+error+"\n");try{save("Detour-test-failure.png");}catch(Throwable ignored){}}
        finally{if(activity!=null)try{ui(()->{NavigationService.end(activity);if(pois!=null)pois.pause();if(journey!=null)journey.clear();});}catch(Throwable ignored){}for(Map.Entry<String,Map<String,?>> item:original.entrySet())restore(item.getKey(),item.getValue());}
        finish(exit,output);
    }
    private Map<?,?> costs(){return (Map<?,?>)field(pois,"detours");}
    private DetourCost delta(String id){return (DetourCost)field(costs().get(id),"cost");}
    private void rejectCost(String json,List<NavPoint> stops){try{MapDataClient.parseCost(json,stops);throw new AssertionError("invalid cost accepted");}catch(AssertionError e){throw e;}catch(Exception good){checks++;}}
    private void preview(NavPoint origin,NavPoint end,RoutePlan plan){ui(()->{call(pane,"pickPlace",new Class<?>[]{NavPoint.class},end);set(journey,"manualOrigin",origin);set(journey,"route",plan);set(journey,"progress",new RouteProgress(plan));call(journey,"drawRoute");journey.refresh();});}
    private void openNear(){ui(()->pois.open());AlertDialog dialog=(AlertDialog)field(pois,"dialog");ui(()->{findExact(dialog.getWindow().getDecorView(),"Gần đích cuối").performClick();dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();});await(()->field(pois,"result")!=null,8000,"POI candidates loaded");}
    private void compare(){ui(()->((View)field(pois,"compare")).performClick());}
    private void cacheCost(List<NavPoint> stops,double meters,double seconds)throws Exception{cacheCostRaw(stops,costBody(stops,meters,seconds));}
    private void cacheCostRaw(List<NavPoint> stops,String body)throws Exception{String url=MapDataClient.costUrl(ROUTER,stops);getTargetContext().getSharedPreferences("tx8_detour_cache",0).edit().putString(Integer.toHexString(url.hashCode()),new JSONObject().put("url",url).put("at",System.currentTimeMillis()).put("body",body).toString()).commit();}
    private String costBody(List<NavPoint> stops,double meters,double seconds)throws Exception{JSONArray waypoints=new JSONArray(),legs=new JSONArray();for(NavPoint p:stops)waypoints.put(new JSONObject().put("location",new JSONArray().put(p.longitude).put(p.latitude)));for(int i=1;i<stops.size();i++)legs.put(new JSONObject().put("distance",meters/(stops.size()-1)).put("duration",seconds/(stops.size()-1)));return new JSONObject().put("code","Ok").put("waypoints",waypoints).put("routes",new JSONArray().put(new JSONObject().put("distance",meters).put("duration",seconds).put("legs",legs))).toString();}
    private void seedPois(NavPoint end,List<NavPoint> points)throws Exception{JSONArray array=new JSONArray();for(int i=0;i<points.size();i++){NavPoint p=points.get(i);array.put(new JSONObject().put("type","node").put("id",i+1).put("lat",p.latitude).put("lon",p.longitude).put("tags",new JSONObject().put("amenity",i==1?"parking":"fuel").put("name",p.name)));}String query=PoiArea.near(end).query("all");getTargetContext().getSharedPreferences("tx8_poi_cache",0).edit().putString(PoiDataClient.cacheKey(POIS,query),new JSONObject().put("at",System.currentTimeMillis()).put("endpoint",POIS).put("query",query).put("body",new JSONObject().put("elements",array).toString()).toString()).commit();}
    private void saveCostBody(List<NavPoint> points,String name)throws Exception{String url=MapDataClient.costUrl(MapDataClient.OSRM,points),entry=getTargetContext().getSharedPreferences("tx8_detour_cache",0).getString(Integer.toHexString(url.hashCode()),"{}");String body=new JSONObject(entry).getString("body");try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){out.write(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
    private NavPoint p(double lat,double lon,String name){return new NavPoint(lat,lon,name,"");}
    private RoutePlan plan(NavPoint a,NavPoint b){double m=NavPoint.distance(a,b);return new RoutePlan(Arrays.asList(a,b),Arrays.asList(new RoutePlan.Step("depart","straight","",0,0,a),new RoutePlan.Step("arrive","straight","",0,m,b)),m,m/10);}
    private boolean sameSelected(NavPoint p){NavPoint selected=(NavPoint)field(journey,"selected");return selected!=null&&selected.title().equals(p.title())&&NavPoint.distance(selected,p)<1;}
    private NavigationService service(){try{Field f=NavigationService.class.getDeclaredField("instance");f.setAccessible(true);return (NavigationService)f.get(null);}catch(Exception e){throw new RuntimeException(e);}}
    private void stopGps(){ui(()->{call(pane,"stopLocations");if(NavigationService.running())((LocationManager)field(service(),"locations")).removeUpdates(service());});}
    private void inject(NavPoint p){stopGps();Location fix=new Location("detour-test-fixture");fix.setLatitude(p.latitude);fix.setLongitude(p.longitude);fix.setAccuracy(8);fix.setTime(System.currentTimeMillis());fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());ui(()->{if(NavigationService.running())service().onLocationChanged(fix);else pane.onLocationChanged(fix);});}
    private void primary(){ui(()->((View)field(journey,"primary")).performClick());}
    private Object field(Object o,String key){try{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
    private void set(Object o,String key,Object value){try{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);f.set(o,value);}catch(Exception e){throw new RuntimeException(e);}}
    private boolean bool(Object o,String key){return (Boolean)field(o,key);}
    private void call(Object o,String name){call(o,name,new Class<?>[0]);}
    private void call(Object o,String name,Class<?>[] types,Object...args){try{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,args);}catch(Exception e){throw new RuntimeException(e);}}
    private View findExact(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().equals(text))return v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View child=findExact(((ViewGroup)v).getChildAt(i),text);if(child!=null)return child;}return null;}
    private boolean contains(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().contains(text))return true;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(contains(((ViewGroup)v).getChildAt(i),text))return true;return false;}
    private String asset(String name){try(InputStream in=getContext().getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}catch(Exception e){throw new RuntimeException(e);}}
    private void restore(String name,Map<String,?> values){SharedPreferences.Editor e=getTargetContext().getSharedPreferences(name,0).edit().clear();for(Map.Entry<String,?> item:values.entrySet()){String key=item.getKey();Object v=item.getValue();if(v instanceof String)e.putString(key,(String)v);else if(v instanceof Boolean)e.putBoolean(key,(Boolean)v);else if(v instanceof Integer)e.putInt(key,(Integer)v);else if(v instanceof Long)e.putLong(key,(Long)v);else if(v instanceof Float)e.putFloat(key,(Float)v);}e.commit();}
    private void shell(String cmd){try{ParcelFileDescriptor p=getUiAutomation().executeShellCommand(cmd);try(FileInputStream in=new FileInputStream(p.getFileDescriptor())){byte[] b=new byte[1024];while(in.read(b)!=-1){}}p.close();}catch(Exception e){throw new RuntimeException(e);}}
    private void save(String name){android.graphics.Bitmap image=getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}catch(Exception e){throw new RuntimeException(e);}finally{image.recycle();}}
    private interface Condition{boolean ok();}
    private void await(Condition c,long timeout,String label){long end=SystemClock.uptimeMillis()+timeout;while(SystemClock.uptimeMillis()<end){if(c.ok()){checks++;return;}pause(100);}throw new AssertionError(label);}
    private void pause(long millis){SystemClock.sleep(millis);waitForIdleSync();}
    private void ui(Runnable code){runOnMainSync(code);waitForIdleSync();}
    private void expect(boolean value,String label){if(!value)throw new AssertionError(label);checks++;}
}
