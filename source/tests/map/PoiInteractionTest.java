package vn.tx8.tests;

import android.app.*;
import android.content.*;
import android.content.SharedPreferences;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import org.json.*;
import org.maplibre.android.maps.MapLibreMap;
import vn.tx8.map.*;
import vn.tx8.map.core.*;

/** Only the hidden emulator receives synthetic coordinates/cache; preferences are restored. */
public final class PoiInteractionTest extends Instrumentation {
    private Activity activity;private NativeMapPane pane;private JourneyPanel journey;private PoiPanel pois;
    private int checks;private final Map<String,Map<String,?>> original=new HashMap<>();
    private static final String FIXTURE_ENDPOINT="https://poi-fixture.invalid/api/interpreter";
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();int exit=0;
        for(String key:new String[]{"tx8_map","tx8_home","tx8_map_places","tx8_map_services","tx8_map_cache","tx8_poi_cache"})original.put(key,new HashMap<>(getTargetContext().getSharedPreferences(key,0).getAll()));
        try{
            getTargetContext().getSharedPreferences("tx8_map",0).edit().remove("map_theme").commit();
            PoiArea sampleArea=PoiArea.near(p(10.7769,106.7009,"HCM"));String captured=asset("poi-hcm.json");
            PoiDataClient.Result parsed=PoiDataClient.parse(captured,sampleArea,"all",System.currentTimeMillis(),false);
            expect(!parsed.items.isEmpty(),"captured OSM data has real nearby amenities");expect(parsed.items.size()<=20,"visible results are bounded");
            for(Poi item:parsed.items)expect(item.distance<=2000&&(item.category.equals("fuel")||item.category.equals("parking")),"result category and radius are verified locally");
            for(String category:new String[]{"fuel","parking"})for(Poi item:PoiDataClient.parse(captured,sampleArea,category,0,false).items)expect(item.category.equals(category),"category filter is enforced on response");
            for(String bad:new String[]{"{}","{\"remark\":\"runtime error\",\"elements\":[]}","<html>server unavailable</html>"}){try{PoiDataClient.parse(bad,sampleArea,"all",0,false);throw new AssertionError("incomplete/error response accepted");}catch(AssertionError e){throw e;}catch(Exception good){checks++;}}
            expect(PoiDataClient.parse("{\"elements\":[]}",sampleArea,"all",0,false).items.isEmpty(),"valid empty data is distinct from server error");
            for(String bad:new String[]{"http://host/api/interpreter","https://u:p@host/api/interpreter","https://host/api/interpreter?q=a","https://host/#secret","garbage"}){try{PoiDataClient.validateEndpoint(bad);throw new AssertionError("bad endpoint accepted");}catch(IllegalArgumentException good){checks++;}}
            expect(PoiDataClient.validateEndpoint(PoiDataClient.DEFAULT).equals(PoiDataClient.DEFAULT),"default HTTPS endpoint validates");
            PoiDataClient client=new PoiDataClient(getTargetContext());getTargetContext().getSharedPreferences("tx8_poi_cache",0).edit().clear().commit();client.setEndpoint(PoiDataClient.DEFAULT);
            PoiDataClient.Result live=client.search(sampleArea,"all",new MapDataClient.Request());expect(!live.items.isEmpty()&&!live.cached,"real Android HTTPS POST returns POIs");
            PoiDataClient.Result cached=client.search(sampleArea,"all",new MapDataClient.Request());expect(cached.cached&&cached.fetchedAt==live.fetchedAt,"24h cache preserves observation timestamp");
            RoutePlan realRoute=MapDataClient.parseRoute(asset("osrm-saigon.json"));PoiDataClient.Result along=client.search(PoiArea.along(realRoute,0),"all",new MapDataClient.Request());expect(!along.items.isEmpty(),"real Overpass accepts bounded route-polyline query");
            MapDataClient.Request cancelled=new MapDataClient.Request();cancelled.cancel();try{client.search(sampleArea,"all",cancelled);throw new AssertionError("cancel ignored");}catch(IOException good){checks++;}
            activity=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(),"vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Object homeHost=field(activity,"mapHost");pane=(NativeMapPane)field(homeHost,"nativeMap");journey=(JourneyPanel)field(pane,"journey");pois=(PoiPanel)field(journey,"poiPanel");await(()->bool(pane,"styleReady"),30000,"native basemap ready");
            shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_FINE_LOCATION");shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_COARSE_LOCATION");ui(()->{pane.permissionResult();call(pane,"stopLocations");});
            NavPoint origin=p(10.7769,106.7009,"Xuất phát thử"),end=p(10.7769,106.7109,"Đích giữ lại"),gas=p(10.7769,106.7059,"Cây xăng thử"),parking=p(10.7775,106.7089,"Bãi đỗ thử");
            String fixture=fixture(gas,parking);PoiArea near=PoiArea.near(end);PoiDataClient.Result filtered=PoiDataClient.parse(fixture,near,"all",0,false);
            expect(filtered.items.size()==2,"private, no-car, invalid and duplicate amenities are removed");
            Poi fuel=null,park=null;for(Poi item:filtered.items){if(item.category.equals("fuel"))fuel=item;else park=item;}
            expect(fuel!=null&&park!=null,"fuel and parking coexist");expect(park.areaCenter&&park.details().contains("tâm khu vực"),"way center is not advertised as an entrance");
            expect(park.details().contains("Chưa rõ phí")&&park.details().contains("Quyền vào chưa rõ"),"missing availability/access/fee stays unknown");
            expect(fuel.details().contains("24/7")&&fuel.details().contains("Chưa có giá nhiên liệu"),"supplied OSM metadata is displayed without inventing status");
            client.setEndpoint(FIXTURE_ENDPOINT);RoutePlan plan=plan(origin,end);pick(end);ui(()->{set(journey,"manualOrigin",origin);set(journey,"route",plan);set(journey,"progress",new RouteProgress(plan));call(journey,"drawRoute");journey.refresh();});
            cachePoi(PoiArea.along(plan,0),"all",fixture);cachePoi(near,"all",fixture);cachePoi(near,"fuel",fixture);cachePoi(near,"parking",fixture);
            ui(()->findExact(journey,"Tiện ích").performClick());final AlertDialog dialog=(AlertDialog)field(pois,"dialog");expect(dialog.isShowing(),"POI entry is accessible from destination card");
            expect(field(pois,"request")==null,"opening discovery performs no automatic network search");
            ui(()->findExact(dialog.getWindow().getDecorView(),"Gần đích cuối").performClick());ui(()->dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());await(()->field(pois,"result")!=null,8000,"near destination search returns cached fixture");
            expect(((List<?>)field(pois,"markers")).size()==2,"POIs draw as independent numbered map markers");
            expect(field(journey,"route")==plan&&sameSelected(end),"discovering POIs preserves trip and destination");
            expect(((TextView)field(pois,"state")).getText().toString().contains("Lưu lúc"),"cached results display their observation time");save("Tien-ich-gan-dich.png");
            ui(()->findExact(dialog.getWindow().getDecorView(),"Cây xăng").performClick());ui(()->dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());await(()->field(pois,"result")!=null,8000,"fuel filter search completes");
            expect(((PoiDataClient.Result)field(pois,"result")).items.size()==1,"fuel category hides parking results");
            ui(()->findExact(dialog.getWindow().getDecorView(),"Tất cả").performClick());ui(()->dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());await(()->((List<?>)field(pois,"markers")).size()==2,8000,"combined markers restored");
            ui(()->((LinearLayout)field(pois,"results")).getChildAt(0).performClick());final AlertDialog detail=(AlertDialog)field(pois,"detailsDialog");expect(detail.isShowing(),"POI row opens details");
            ui(()->detail.getButton(AlertDialog.BUTTON_NEUTRAL).performClick());pause(800);expect(sameSelected(end)&&field(journey,"route")==plan,"viewing a POI on map never changes destination");
            expect(!bool(pane,"following"),"inspecting POI releases camera follow only");save("Tien-ich-tren-ban-do.png");
            ui(()->pane.retry());await(()->bool(pane,"styleReady"),30000,"style reload completes");expect(((List<?>)field(pois,"markers")).size()==2,"POI markers survive style reload");
            final Poi gasPoi=fuel;
            cacheRoute(MapDataClient.OSRM,origin,gas,true);ui(()->call(pois,"showDetails",new Class<?>[]{Poi.class},gasPoi));final AlertDialog addPreview=(AlertDialog)field(pois,"detailsDialog");
            ui(()->addPreview.getButton(AlertDialog.BUTTON_POSITIVE).performClick());await(()->!bool(journey,"routePending"),8000,"preview stop route calculated");
            expect(NavPoint.distance((NavPoint)field(journey,"selected"),gas)<1&&((List<?>)field(journey,"remainingStops")).size()==1,"preview insertion keeps final destination as next leg");
            expect(((NavPoint)((List<?>)field(journey,"remainingStops")).get(0)).title().equals(end.title()),"final destination name preserved");
            // A running trip receives the stop only after a successful route response.
            pick(end);ui(()->{set(journey,"manualOrigin",null);set(journey,"route",plan);set(journey,"progress",new RouteProgress(plan));call(journey,"drawRoute");journey.refresh();});inject(origin);primary();await(()->NavigationService.running()&&NavigationService.current().reading!=null,8000,"foreground guidance started");stopRealGps();inject(origin);
            client.setEndpoint(FIXTURE_ENDPOINT);MapDataClient routes=new MapDataClient(getTargetContext());String failed="https://poi-route-test.invalid/route/v1/driving/";routes.setEndpoints(MapDataClient.PHOTON,failed);
            ui(()->journey.addPoiStop(gasPoi));await(()->NavigationService.current().error&&!NavigationService.current().pending,25000,"failed active insertion is visible");
            expect(NavigationService.current().route==plan&&NavigationService.current().destination.title().equals(end.title())&&NavigationService.current().remaining.isEmpty(),"failed insertion preserves old route and all destinations");
            inject(origin);expect(NavigationService.current().error,"old-route GPS does not erase failed insertion retry");
            cacheRoute(failed,origin,gas,false);inject(origin);primary();await(()->!NavigationService.current().pending&&NavPoint.distance(NavigationService.current().destination,gas)<1,8000,"retry inserts intended POI");
            expect(NavigationService.current().remaining.size()==1&&NavigationService.current().remaining.get(0).title().equals(end.title()),"active insertion keeps original destination queued");expect(NavigationService.current().totalLegs==2,"active insertion updates leg count");
            final boolean[] duplicate={true};ui(()->duplicate[0]=NavigationService.addStop(gas));expect(!duplicate[0],"duplicate next stop rejected");
            // A second POI inserted at a confirmed stop continues with a new leg, not the completed one.
            inject(gas);pause(50);inject(gas);pause(50);inject(gas);expect(NavigationService.current().waiting,"first POI waits for driver at arrival");
            cacheRoute(failed,gas,parking,false);final boolean[] accepted={false};ui(()->accepted[0]=NavigationService.addStop(parking));expect(accepted[0],"POI can be added while waiting at a stop");
            await(()->!NavigationService.current().pending&&NavPoint.distance(NavigationService.current().destination,parking)<1,8000,"new leg reaches newly inserted POI");
            expect(NavigationService.current().completed==1&&NavigationService.current().totalLegs==3&&NavigationService.current().remaining.size()==1,"completed stop is not reinserted into queue");save("Tien-ich-them-vao-hanh-trinh.png");
            ui(()->NavigationService.end(activity));await(()->!NavigationService.running(),8000,"guidance cleanup stops service");routes.setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);
            // Stale/cancelled POI results cannot overwrite a new trip or reopen dialogs.
            pick(end);ui(()->{set(journey,"route",plan);journey.refresh();pois.open();});final AlertDialog staleDialog=(AlertDialog)field(pois,"dialog");
            NavPoint replacement=p(10.78,106.72,"Đích mới");ui(()->{staleDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();call(pane,"pickPlace",new Class<?>[]{NavPoint.class},replacement);});pause(500);
            expect(sameSelected(replacement)&&((List<?>)field(pois,"markers")).isEmpty(),"stale search cannot restore markers after destination changes");ui(()->pois.pause());expect(!staleDialog.isShowing()&&field(pois,"request")==null,"pause cancels query and closes POI UI");
            result.putString("stream","POI_PASS "+checks+" Android checks; live HTTPS POIs, route corridor, filters, cache, markers, active insertion/retry, stops, stale callbacks\n");
        }catch(Throwable e){exit=1;android.util.Log.e("MGPoiTest","FAILED",e);result.putString("stream","POI_FAIL after "+checks+" checks: "+e+"\n");try{save("POI-test-failure.png");}catch(Throwable ignored){}}
        finally{if(activity!=null)try{ui(()->{NavigationService.end(activity);if(pois!=null)pois.pause();if(journey!=null)journey.clear();});}catch(Throwable ignored){}for(Map.Entry<String,Map<String,?>> entry:original.entrySet())restore(entry.getKey(),entry.getValue());}
        finish(exit,result);
    }
    private String fixture(NavPoint gas,NavPoint parking)throws Exception{
        JSONArray values=new JSONArray();values.put(element("node",1,gas,new JSONObject().put("amenity","fuel").put("name",gas.name).put("opening_hours","24/7").put("fee","no")));
        values.put(element("way",2,parking,new JSONObject().put("amenity","parking").put("name",parking.name)));
        values.put(element("node",3,parking,new JSONObject().put("amenity","parking").put("access","private")));
        values.put(element("node",4,parking,new JSONObject().put("amenity","parking").put("motorcar","no")));
        values.put(element("node",5,gas,new JSONObject().put("amenity","fuel")).put("lat",91));
        values.put(element("node",6,gas,new JSONObject().put("amenity","fuel").put("name",gas.name)));
        return new JSONObject().put("elements",values).toString();
    }
    private JSONObject element(String type,long id,NavPoint point,JSONObject tags)throws Exception{JSONObject value=new JSONObject().put("type",type).put("id",id).put("tags",tags);if(type.equals("node"))value.put("lat",point.latitude).put("lon",point.longitude);else value.put("center",new JSONObject().put("lat",point.latitude).put("lon",point.longitude));return value;}
    private NavPoint p(double lat,double lon,String name){return new NavPoint(lat,lon,name,"");}
    private RoutePlan plan(NavPoint from,NavPoint to){double m=NavPoint.distance(from,to);return new RoutePlan(Arrays.asList(from,to),Arrays.asList(new RoutePlan.Step("depart","straight","",0,0,from),new RoutePlan.Step("arrive","straight","",0,m,to)),m,m/10);}
    private void cachePoi(PoiArea area,String kind,String json)throws Exception{String endpoint=new PoiDataClient(getTargetContext()).endpoint(),query=area.query(kind);getTargetContext().getSharedPreferences("tx8_poi_cache",0).edit().putString(PoiDataClient.cacheKey(endpoint,query),new JSONObject().put("at",System.currentTimeMillis()).put("endpoint",endpoint).put("query",query).put("body",json).toString()).commit();}
    private void cacheRoute(String endpoint,NavPoint from,NavPoint to,boolean alternatives)throws Exception{
        double meters=NavPoint.distance(from,to);JSONArray a=new JSONArray().put(from.longitude).put(from.latitude),b=new JSONArray().put(to.longitude).put(to.latitude);
        JSONArray steps=new JSONArray().put(new JSONObject().put("distance",meters).put("maneuver",new JSONObject().put("type","depart").put("location",a))).put(new JSONObject().put("distance",0).put("maneuver",new JSONObject().put("type","arrive").put("location",b)));
        JSONObject route=new JSONObject().put("distance",meters).put("duration",meters/10).put("geometry",new JSONObject().put("type","LineString").put("coordinates",new JSONArray().put(a).put(b))).put("legs",new JSONArray().put(new JSONObject().put("steps",steps)));
        String body=new JSONObject().put("code","Ok").put("routes",new JSONArray().put(route)).toString();String url=endpoint+String.format(Locale.US,"%.6f,%.6f;%.6f,%.6f",from.longitude,from.latitude,to.longitude,to.latitude)+"?overview=full&geometries=geojson&steps=true&alternatives="+alternatives+"&radiuses=250;250";
        getTargetContext().getSharedPreferences("tx8_map_cache",0).edit().putString(Integer.toHexString(url.hashCode()),new JSONObject().put("url",url).put("at",System.currentTimeMillis()).put("body",body).toString()).commit();
    }
    private NavigationService service(){try{Field f=NavigationService.class.getDeclaredField("instance");f.setAccessible(true);return (NavigationService)f.get(null);}catch(Exception e){throw new RuntimeException(e);}}
    private void stopRealGps(){ui(()->{call(pane,"stopLocations");if(NavigationService.running())((LocationManager)field(service(),"locations")).removeUpdates(service());});}
    private void inject(NavPoint point){stopRealGps();Location fix=new Location("poi-test-fixture");fix.setLatitude(point.latitude);fix.setLongitude(point.longitude);fix.setAccuracy(8);fix.setTime(System.currentTimeMillis());fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());ui(()->{if(NavigationService.running())service().onLocationChanged(fix);else pane.onLocationChanged(fix);});}
    private boolean sameSelected(NavPoint point){NavPoint selected=(NavPoint)field(journey,"selected");return selected!=null&&NavPoint.distance(selected,point)<1&&selected.title().equals(point.title());}
    private void primary(){ui(()->((View)field(journey,"primary")).performClick());}
    private void pick(NavPoint point){ui(()->call(pane,"pickPlace",new Class<?>[]{NavPoint.class},point));}
    private Object field(Object o,String name){try{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
    private void set(Object o,String name,Object value){try{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}catch(Exception e){throw new RuntimeException(e);}}
    private boolean bool(Object o,String name){return (Boolean)field(o,name);}
    private void call(Object o,String name){call(o,name,new Class<?>[0]);}
    private void call(Object o,String name,Class<?>[] types,Object...values){try{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,values);}catch(Exception e){throw new RuntimeException(e);}}
    private View findExact(View view,String text){if(view instanceof TextView&&text.equals(((TextView)view).getText().toString()))return view;if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View found=findExact(group.getChildAt(i),text);if(found!=null)return found;}}return null;}
    private String asset(String name){try(InputStream in=getContext().getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}catch(Exception e){throw new RuntimeException(e);}}
    private void restore(String name,Map<String,?> data){SharedPreferences.Editor e=getTargetContext().getSharedPreferences(name,0).edit().clear();for(Map.Entry<String,?> item:data.entrySet()){Object v=item.getValue();String k=item.getKey();if(v instanceof String)e.putString(k,(String)v);else if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else if(v instanceof Integer)e.putInt(k,(Integer)v);else if(v instanceof Long)e.putLong(k,(Long)v);else if(v instanceof Float)e.putFloat(k,(Float)v);}e.commit();}
    private void shell(String command){try{ParcelFileDescriptor p=getUiAutomation().executeShellCommand(command);try(FileInputStream in=new FileInputStream(p.getFileDescriptor())){byte[] b=new byte[1024];while(in.read(b)!=-1){}}p.close();}catch(Exception e){throw new RuntimeException(e);}}
    private void save(String name){android.graphics.Bitmap bitmap=getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}catch(Exception e){throw new RuntimeException(e);}finally{bitmap.recycle();}}
    private interface Condition{boolean ok();}
    private void await(Condition c,long timeout,String label){long end=SystemClock.uptimeMillis()+timeout;while(SystemClock.uptimeMillis()<end){if(c.ok()){checks++;return;}pause(100);}throw new AssertionError(label);}
    private void pause(long millis){SystemClock.sleep(millis);waitForIdleSync();}
    private void ui(Runnable code){runOnMainSync(code);waitForIdleSync();}
    private void expect(boolean value,String label){if(!value)throw new AssertionError(label);checks++;}
}
