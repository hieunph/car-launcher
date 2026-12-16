package vn.tx8.tests;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.location.Location;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import vn.tx8.map.MapDataClient;
import vn.tx8.map.NativeMapPane;
import vn.tx8.map.JourneyPanel;
import vn.tx8.map.NavigationService;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RoutePlan;
import vn.tx8.map.core.RouteProgress;

/** Fixtures are confined to the explicitly selected hidden emulator and restored afterward. */
public final class JourneyInteractionTest extends Instrumentation {
    private Activity activity;
    private NativeMapPane pane;
    private JourneyPanel journey;
    private org.maplibre.android.camera.CameraPosition initialCamera;
    private int checks;
    private final Map<String,Map<String,?>> original=new HashMap<>();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        for(String name:new String[]{"tx8_map","tx8_home","tx8_map_places","tx8_map_services","tx8_map_cache"})original.put(name,new HashMap<>(getTargetContext().getSharedPreferences(name,0).getAll()));
        android.util.Log.i("MGJourneyTest","Initial route host: "+java.net.URI.create(new MapDataClient(getTargetContext()).routeEndpoint()).getHost());
        // A process crash can bypass a fixture's finally block. Repair only this
        // lab's known reserved test hosts; preserve all other original settings.
        Map<String,Object> services=new HashMap<>(original.get("tx8_map_services"));
        for(String key:new String[]{"osrm","overpass"}){
            Object value=services.get(key);if(value instanceof String){String host=java.net.URI.create((String)value).getHost();
                if(java.util.Arrays.asList("detour-fixture.invalid","detour-poi.invalid","poi-fixture.invalid","poi-route-test.invalid","journey-test.invalid","roadmap-test.invalid").contains(host))services.put(key,key.equals("osrm")?MapDataClient.OSRM:vn.tx8.map.PoiDataClient.DEFAULT);
            }
        }original.put("tx8_map_services",services);
        new MapDataClient(getTargetContext()).setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);
        getTargetContext().getSharedPreferences("tx8_map",0).edit().remove("map_theme").putBoolean("course_up",true).commit();
        try{
            getTargetContext().getSharedPreferences("tx8_map_places",0).edit().remove("saved").commit();
            String sample=asset("osrm-saigon.json"),places=asset("photon-saigon.json");
            RoutePlan parsed=MapDataClient.parseRoute(sample);
            expect(parsed.points.size()>10&&parsed.steps.size()>=3,"real OSRM fixture has geometry and steps");
            expect(parsed.meters>700&&parsed.meters<1000&&parsed.seconds>0,"route metrics use provider values");
            expect(parsed.points.get(0).longitude>100&&parsed.points.get(0).latitude<20,"GeoJSON longitude/latitude order preserved");
            expect(MapDataClient.parsePlaces(places).size()>0,"real Photon fixture parsed");
            expect(MapDataClient.parsePlaces("{\"features\":[{\"geometry\":{\"type\":\"Point\",\"coordinates\":[999,0]},\"properties\":{}}]}").isEmpty(),"invalid search coordinates discarded");
            expect(MapDataClient.parsePlaces("{\"features\":[]}").isEmpty(),"empty results accepted");
            org.json.JSONObject invalidRoute=new org.json.JSONObject(sample);invalidRoute.getJSONArray("routes").getJSONObject(0).put("distance",1);
            for(String bad:new String[]{"{}","{\"code\":\"NoRoute\"}",invalidRoute.toString()}){
                try{MapDataClient.parseRoute(bad);throw new AssertionError("bad route accepted");}catch(AssertionError error){throw error;}catch(Exception good){checks++;}
            }
            for(String url:new String[]{"http://host/api/","https://user:secret@host/api/","https://host/api/?key=x","https://host/api/#bad","garbage"}){
                try{MapDataClient.endpoint(url);throw new AssertionError("bad endpoint accepted");}catch(IllegalArgumentException good){checks++;}
            }
            expect(MapDataClient.endpoint("https://example.org/api").equals("https://example.org/api/"),"HTTPS endpoint normalized");
            MapDataClient.Request cancelled=new MapDataClient.Request();cancelled.cancel();try{cancelled.check();throw new AssertionError("cancel ignored");}catch(java.io.IOException good){checks++;}

            activity=startActivitySync(new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(),"vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Object host=field(activity,"mapHost");pane=(NativeMapPane)field(host,"nativeMap");journey=(JourneyPanel)field(pane,"journey");
            await(()->bool(pane,"styleReady"),30000,"map ready");
            ui(()->initialCamera=((MapLibreMap)field(pane,"map")).getCameraPosition());
            shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_FINE_LOCATION");shell("pm grant "+getTargetContext().getPackageName()+" android.permission.ACCESS_COARSE_LOCATION");
            ui(()->{pane.permissionResult();call(pane,"stopLocations");});pause(300);
            // Search runs through the same Android HTTP client, at most one live Photon query.
            MapDataClient client=(MapDataClient)field(journey,"client");
            List<NavPoint> live=client.search("Ben Thanh Ho Chi Minh",new NavPoint(10.7769,106.7009,"",""),new MapDataClient.Request());
            expect(!live.isEmpty(),"Photon search works through Android HTTPS");
            ui(()->journey.openSearch());pause(250);AlertDialog search=(AlertDialog)field(journey,"searchDialog");
            EditText input=(EditText)findClass(search.getWindow().getDecorView(),EditText.class);
            final AlertDialog firstSearch=search;
            ui(()->{set(pane,"styleReady",false);input.setText("10.7722,106.6958");findText(firstSearch.getWindow().getDecorView(),"Tìm").performClick();});pause(700);
            expect(!search.isShowing(),"coordinate entry chooses destination without network");
            NavPoint chosen=(NavPoint)field(journey,"selected");expect(Math.abs(chosen.latitude-10.7722)<.00001,"selected coordinate is exact");
            expect(((View)field(journey,"card")).isShown(),"destination card visible");
            expect(field(pane,"pinnedPoint")!=null&&field(pane,"pin")==null,"coordinate destination retained while basemap unavailable");
            ui(()->pane.retry());await(()->bool(pane,"styleReady"),30000,"basemap retry loads style for pending point");
            expect(field(pane,"pin")!=null,"pending destination marker appears after basemap loads");
            ui(()->((View)field(journey,"secondary")).performClick());
            expect(getTargetContext().getSharedPreferences("tx8_map_places",0).getString("saved","[]").contains("10.7722"),"bookmark is stored locally");
            ui(()->journey.openSearch());pause(250);search=(AlertDialog)field(journey,"searchDialog");
            expect(contains(search.getWindow().getDecorView(),"Tọa độ đã nhập"),"saved place is available without a network search");final AlertDialog closeSearch=search;ui(()->closeSearch.dismiss());

            NavPoint origin=new NavPoint(10.7769,106.7009,"Điểm thử xuất phát","TP.HCM");
            pick(origin);ui(()->journey.showPlaceMenu());pause(200);AlertDialog menu=(AlertDialog)field(journey,"menuDialog");
            final AlertDialog originMenu=menu;
            ui(()->originMenu.getListView().performItemClick(originMenu.getListView().getChildAt(2),2,2));
            expect(field(journey,"manualOrigin")!=null&&field(journey,"selected")==null,"long-press menu can set origin before choosing destination");
            pick(new NavPoint(10.7722,106.6958,"Bến Thành","Điểm thử tuyến ô tô"));
            primary();await(()->!bool(journey,"routePending"),35000,"route request completes");
            RoutePlan route=(RoutePlan)field(journey,"route");expect(route!=null&&!bool(journey,"routeError"),"real OSRM route loaded through Android HTTPS");
            expect(((View)field(pane,"overview")).isShown(),"overview is available after a route loads");
            expect(!bool(journey,"navigating"),"route starts as preview, not automatic guidance");
            MapLibreMap map=(MapLibreMap)field(pane,"map");
            await(()->{final boolean[] source={false};ui(()->source[0]=map.getStyle().getSource("mg-home-route")!=null);return source[0];},10000,"route GeoJSON rendered in native style");
            expect(((TextView)field(journey,"summary")).getText().toString().contains("Ước tính"),"preview explains estimated duration without traffic");
            setMapTheme(true);await(()->bool(pane,"styleReady")&&((String)field(pane,"styleUrl")).endsWith("/liberty"),30000,"light style loaded with route");pause(1400);
            expect(hasRoute(map),"route survives switching to light style");
            expect(((TextView)field(journey,"utilities")).getCurrentTextColor()==((TextView)field(journey,"secondary")).getCurrentTextColor(),"utilities stay legible on light route card");
            save("Tuyen-ban-do-sang.png");
            setMapTheme(false);await(()->bool(pane,"styleReady"),30000,"dark style loaded with route");pause(1600);
            expect(hasRoute(map),"route survives style change");save("Tuyen-xem-truoc.png");
            final boolean[] ordered={false};ui(()->{List<org.maplibre.android.style.layers.Layer> layers=map.getStyle().getLayers();int line=-1,road=-1,position=layers.size();for(int i=0;i<layers.size();i++){org.maplibre.android.style.layers.Layer layer=layers.get(i);String id=layer.getId();if(id.equals("mg-home-route-line"))line=i;else if(id.startsWith("mapbox-location-")||id.contains(".annotations"))position=Math.min(position,i);else if(!id.startsWith("mg-home-route")&&(layer instanceof org.maplibre.android.style.layers.LineLayer||layer instanceof org.maplibre.android.style.layers.FillLayer))road=i;}ordered[0]=line>road&&line<position;});
            expect(ordered[0],"route line stays above roads and below the GPS puck");

            inject(route.points.get(0));primary();pause(200);menu=(AlertDialog)field(journey,"menuDialog");
            final AlertDialog confirm=menu;ui(()->confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
            await(()->!bool(journey,"routePending"),35000,"GPS route replaces manual preview");
            expect(field(journey,"manualOrigin")==null,"start route switches explicitly from manual origin to GPS");
            primary();await(()->NavigationService.running()&&field(journey,"reading")!=null,8000,"location foreground service starts");expect(bool(journey,"navigating"),"start enables foreground visual guidance");
            expect(((View)field(journey,"maneuver")).isShown(),"maneuver banner visible");
            expect(((TextView)field(journey,"primary")).getText().toString().equals("Dừng"),"stop guidance action visible");
            verifyGuidanceCamera(map, ((RoutePlan)field(journey,"route")).points.get(0));
            RouteProgress.Reading initial=(RouteProgress.Reading)field(journey,"reading");
            route=(RoutePlan)field(journey,"route");inject(route.points.get(route.points.size()/2));pause(900);
            RouteProgress.Reading moving=(RouteProgress.Reading)field(journey,"reading");
            expect(moving.remainingMeters<initial.remainingMeters,"new GPS samples advance remaining route");
            Location fine=(Location)field(pane,"fix");Location coarse=new Location(fine);coarse.setAccuracy(800);coarse.setLatitude(fine.getLatitude()+.02);coarse.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            ui(()->pane.onLocationChanged(coarse));expect(field(pane,"fix")==fine,"coarse network fix cannot replace a recent precise GPS fix");
            expect(((TextView)field(journey,"maneuver")).getText().toString().length()>5,"visual turn instruction is populated");save("Chi-dan-re.png");
            Location current=(Location)field(pane,"fix");Location stale=new Location(current);stale.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos()-20000000000L);
            ui(()->{set(service(),"fix",stale);call(service(),"publish",new Class<?>[]{boolean.class},true);});
            expect(((TextView)field(journey,"maneuver")).getText().toString().contains("chờ GPS"),"stale GPS pauses guidance text");
            expect(((RouteProgress.Reading)field(journey,"reading")).remainingMeters==moving.remainingMeters,"time alone cannot advance route progress");
            ui(()->set(pane,"fix",null));inject(route.points.get(route.points.size()/2));
            NavPoint off=new NavPoint(route.points.get(0).latitude+.003,route.points.get(0).longitude+.003,"","");
            ui(()->set(service(),"lastReroute",SystemClock.elapsedRealtime()));inject(off);
            expect(((RouteProgress.Reading)field(journey,"reading")).offRoute,"off-route GPS produces an off-route state");
            expect(((TextView)field(journey,"maneuver")).getText().toString().contains("ngoài tuyến"),"off-route banner is explicit");
            RoutePlan beforeFailure=route;
            client.setEndpoints(MapDataClient.PHOTON,"https://journey-test.invalid/route/v1/driving/");
            ui(()->{set(service(),"lastReroute",SystemClock.elapsedRealtime()-61000);set(service(),"offRouteSince",SystemClock.elapsedRealtime()-11000);set(service(),"offRouteSamples",3);});inject(off);
            await(()->!bool(journey,"routePending")&&bool(journey,"routeError"),30000,"failed automatic reroute has error state");
            expect(bool(journey,"navigating")&&field(journey,"route")==beforeFailure,"failed reroute retains previous route and navigation state");
            expect(((TextView)field(journey,"primary")).getText().toString().equals("Thử lại"),"failed reroute offers retry");
            ui(()->{((View)field(journey,"primary")).performClick();journey.pause();journey.resume();});pause(600);
            await(()->!bool(journey,"routePending"),30000,"background reroute completes after UI pauses");expect(field(journey,"route")==beforeFailure&&NavigationService.running(),"failed background reroute retains route independently of UI");
            client.setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);
            NavPoint end=route.points.get(route.points.size()-1);inject(end);
            Location same=(Location)field(pane,"fix");ui(()->journey.onLocation(same));ui(()->journey.onLocation(same));
            expect(!bool(journey,"arrived"),"repeated callbacks for the same GPS fix cannot confirm arrival");
            pause(60);inject(end);pause(60);inject(end);
            expect(bool(journey,"arrived")&&!bool(journey,"navigating"),"three distinct precise endpoint fixes confirm arrival");
            expect(((TextView)field(journey,"summary")).getText().toString().contains("Đã đến"),"arrival summary visible");
            // Clear through the real menu, checking that source and overlays leave no stale route.
            ui(()->journey.showPlaceMenu());menu=(AlertDialog)field(journey,"menuDialog");final AlertDialog clear=menu;
            ui(()->clear.getListView().performItemClick(clear.getListView().getChildAt(4),4,4));
            expect(field(journey,"route")==null&&field(journey,"selected")==null,"clear removes active destination and route");
            expect(!hasRoute(map),"route source removed when clearing");
            expect(((View)field(journey,"search")).isShown()&&!((View)field(journey,"card")).isShown(),"empty map returns to search layout");
            roadmapChecks(sample);
            result.putString("stream","JOURNEY_PASS "+checks+" Android checks; live search/routing, bookmarks, preview, GPS guidance, style, arrival\n");
        }catch(Throwable error){code=1;android.util.Log.e("MGJourneyTest","FAILED",error);result.putString("stream","JOURNEY_FAIL after "+checks+" checks: "+error+"\n");try{save("Journey-test-failure.png");}catch(Throwable ignored){}}
        finally{
            if(journey!=null)try{ui(()->{journey.clear();journey.pause();call(pane,"clearJourneyPin");set(pane,"fix",null);Object light=original.get("tx8_home").get("light_theme");pane.applyTheme(light==null||(Boolean)light);if(initialCamera!=null)((MapLibreMap)field(pane,"map")).moveCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(initialCamera));});}catch(Throwable ignored){}
            for(Map.Entry<String,Map<String,?>> item:original.entrySet())restore(item.getKey(),item.getValue());
        }
        finish(code,result);
    }
    private NavigationService service(){try{Field f=NavigationService.class.getDeclaredField("instance");f.setAccessible(true);return (NavigationService)f.get(null);}catch(Exception e){throw new RuntimeException(e);}}
    private void roadmapChecks(String sample)throws Exception{
        org.json.JSONObject backup=new org.json.JSONObject().put("format","mg-home-places-v1");
        for(String key:new String[]{"saved","recent","home","work"})backup.put(key,new org.json.JSONArray());
        expect(JourneyPanel.validatedBackup(backup.toString()).getJSONArray("saved").length()==0,"valid local backup accepted");
        org.json.JSONObject invalid=new org.json.JSONObject(backup.toString());invalid.getJSONArray("home").put(new org.json.JSONObject().put("lat",999).put("lon",0));
        for(String text:new String[]{"{}",invalid.toString()}){try{JourneyPanel.validatedBackup(text);throw new AssertionError("invalid import accepted");}catch(AssertionError e){throw e;}catch(Exception good){checks++;}}
        org.json.JSONObject multiple=new org.json.JSONObject(sample);org.json.JSONObject second=new org.json.JSONObject(multiple.getJSONArray("routes").getJSONObject(0).toString());second.put("duration",second.getDouble("duration")+60);multiple.getJSONArray("routes").put(second);
        List<RoutePlan> choices=MapDataClient.parseRoutes(multiple.toString());expect(choices.size()==2,"parser keeps alternatives actually supplied by backend");
        RoutePlan plan=choices.get(0);NavPoint origin=plan.points.get(0),end=plan.points.get(plan.points.size()-1);
        pick(new NavPoint(end.latitude,end.longitude,"Điểm kiểm tra lộ trình",""));
        ui(()->{call(journey,"setShortcut",new Class<?>[]{String.class},"home");call(journey,"setShortcut",new Class<?>[]{String.class},"work");});
        SharedPreferences places=getTargetContext().getSharedPreferences("tx8_map_places",0);
        expect(places.getString("home","[]").contains("Điểm kiểm tra"),"Home shortcut stored locally");expect(places.getString("work","[]").contains("Điểm kiểm tra"),"Work shortcut stored separately");
        ui(()->journey.openSearch());AlertDialog dialog=(AlertDialog)field(journey,"searchDialog");
        expect(contains(dialog.getWindow().getDecorView(),"⌂ Nhà")&&contains(dialog.getWindow().getDecorView(),"⌂ Công ty"),"Home and Work appear in search shortcuts");ui(()->dialog.dismiss());
        ui(()->{set(journey,"route",plan);set(journey,"progress",new RouteProgress(plan));set(journey,"alternatives",choices);call(journey,"drawRoute");journey.refresh();});
        ui(()->((View)field(journey,"secondary")).performClick());AlertDialog routes=(AlertDialog)field(journey,"menuDialog");
        ui(()->routes.getListView().performItemClick(routes.getListView().getChildAt(1),1,1));
        expect(field(journey,"route")==choices.get(1),"selecting an alternative changes the active route");
        SharedPreferences mapPrefs=getTargetContext().getSharedPreferences("tx8_map",0);
        ui(()->{mapPrefs.edit().putString("map_theme","dark").commit();pane.applyTheme(true);});await(()->bool(pane,"styleReady"),30000,"forced dark style loads");expect(!bool(pane,"light"),"manual dark override ignores Home light setting");
        ui(()->{mapPrefs.edit().putString("map_theme","auto").commit();pane.applyTheme(false);});await(()->bool(pane,"styleReady"),30000,"time-based style loads");int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);expect(bool(pane,"light")== (hour>=6&&hour<18),"automatic map theme uses stated 06–18 local schedule");
        ui(()->{mapPrefs.edit().putString("map_theme","home").commit();pane.applyTheme(false);});await(()->bool(pane,"styleReady"),30000,"Home-linked style restored");
        ui(()->journey.showPlaceMenu());AlertDialog stepMenu=(AlertDialog)field(journey,"menuDialog");ui(()->stepMenu.getListView().performItemClick(stepMenu.getListView().getChildAt(13),13,13));AlertDialog stepList=(AlertDialog)field(journey,"menuDialog");expect(stepList.getListView().getCount()==choices.get(1).steps.size(),"step list remains available while previewing alternatives");ui(()->stepList.dismiss());
        final int width=pane.getWidth();Object map=field(pane,"map");
        ui(()->{set(activity,"mapExpanded",true);call(activity,"applyMapExpansion");});pause(700);
        expect(pane.getWidth()>width+100,"expanded mode gives map more width");expect(field(pane,"map")==map,"expansion keeps the same native renderer and route");
        expect(((View)field(activity,"homeLeft")).getVisibility()==View.GONE,"car and media columns collapse while map expanded");
        expect(((View)field(activity,"quickApps")).isShown()&&((View)field(activity,"quickMusic")).isShown(),"expanded map retains apps and music shortcuts");save("Ban-do-mo-rong.png");
        ui(()->activity.onBackPressed());pause(400);expect(pane.getWidth()==width,"Back collapses expanded map without losing renderer");
        // Exercise adding, reordering and deleting stops through the real menus.
        NavPoint stop=NavPoint.parse(plan.points.get(plan.points.size()/2).coordinates());cacheLeg(origin,stop,true);cacheLeg(origin,end,true);
        ui(()->{set(journey,"manualOrigin",origin);journey.showPlaceMenu();});AlertDialog stopMenu=(AlertDialog)field(journey,"menuDialog");
        ui(()->stopMenu.getListView().performItemClick(stopMenu.getListView().getChildAt(7),7,7));AlertDialog stopSearch=(AlertDialog)field(journey,"searchDialog");EditText stopInput=(EditText)findClass(stopSearch.getWindow().getDecorView(),EditText.class);
        ui(()->{stopInput.setText(stop.coordinates());findText(stopSearch.getWindow().getDecorView(),"Tìm").performClick();});await(()->!bool(journey,"routePending"),8000,"adding a stop recalculates first leg");
        expect(NavPoint.distance((NavPoint)field(journey,"selected"),stop)<2&&((List<?>)field(journey,"remainingStops")).size()==1,"new stop becomes first leg and keeps final destination");
        expect(field(journey,"manualOrigin")==origin,"adding stop preserves manual preview origin");
        ui(()->call(journey,"editStops"));AlertDialog order=(AlertDialog)field(journey,"menuDialog");ui(()->order.getListView().performItemClick(order.getListView().getChildAt(0),0,0));AlertDialog orderActions=(AlertDialog)field(journey,"menuDialog");ui(()->orderActions.getListView().performItemClick(orderActions.getListView().getChildAt(1),1,1));await(()->!bool(journey,"routePending"),8000,"reordering stops recalculates first leg");
        expect(NavPoint.distance((NavPoint)field(journey,"selected"),end)<2,"moving a stop down changes the first destination");
        ui(()->call(journey,"editStops"));AlertDialog remove=(AlertDialog)field(journey,"menuDialog");ui(()->remove.getListView().performItemClick(remove.getListView().getChildAt(1),1,1));AlertDialog removeActions=(AlertDialog)field(journey,"menuDialog");ui(()->removeActions.getListView().performItemClick(removeActions.getListView().getChildAt(2),2,2));await(()->!bool(journey,"routePending"),8000,"removing stop keeps route usable");
        expect(((List<?>)field(journey,"remainingStops")).isEmpty(),"removing stop updates queue and leg count");
        ui(()->{set(journey,"route",plan);set(journey,"manualOrigin",null);journey.refresh();});inject(origin);primary();
        await(()->NavigationService.running()&&field(journey,"reading")!=null,8000,"background trip starts");
        final RouteProgress.Reading before=(RouteProgress.Reading)field(journey,"reading");
        android.app.NotificationManager manager=getTargetContext().getSystemService(android.app.NotificationManager.class);
        expect(notice(manager)!=null,"ongoing navigation notification is posted");
        getTargetContext().startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await(()->!bool(activity,"homeVisible"),8000,"Home pauses when another application opens");
        expect(NavigationService.running(),"navigation service survives leaving Home");expect(!(Boolean)field(pane,"listening"),"paused MapView owns no GPS listener");
        Location middle=new Location("background-test-fixture");NavPoint midpoint=plan.points.get(plan.points.size()/2);middle.setLatitude(midpoint.latitude);middle.setLongitude(midpoint.longitude);middle.setAccuracy(8);middle.setTime(System.currentTimeMillis());middle.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        ui(()->{((android.location.LocationManager)field(service(),"locations")).removeUpdates(service());service().onLocationChanged(middle);});expect(NavigationService.current().reading.remainingMeters<before.remainingMeters,"GPS advances trip while Home is paused");
        ui(()->{set(service(),"lastReroute",SystemClock.elapsedRealtime());});
        notice(manager).getNotification().contentIntent.send();await(()->bool(activity,"homeVisible"),10000,"notification returns directly to Home map");
        await(()->{
            final boolean[] connected={false};ui(()->{NavigationService.State state=NavigationService.current();connected[0]=bool(pane,"resumed")&&state!=null&&field(journey,"reading")==state.reading;});return connected[0];
        },10000,"Home reconnects to current trip state");
        expect(field(pane,"map")==map,"opening music/settings does not recreate the map renderer");
        // Stop is exercised through the actual notification PendingIntent.
        notice(manager).getNotification().actions[0].actionIntent.send();await(()->!NavigationService.running(),8000,"notification Stop ends background guidance");
        await(()->notice(manager)==null,8000,"Stop removes ongoing navigation notification");
        await(()->!bool(journey,"navigating"),8000,"Home receives notification Stop");
        // A stop uses its own leg and requires explicit continuation; fixture responses stay private.
        ui(()->{call(pane,"pickPlace",new Class<?>[]{NavPoint.class},new NavPoint(end.latitude,end.longitude,"Điểm dừng thử",""));set(journey,"route",plan);set(journey,"manualOrigin",null);
            ((List<NavPoint>)field(journey,"remainingStops")).add(new NavPoint(origin.latitude,origin.longitude,"Đích sau điểm dừng",""));set(journey,"totalLegs",2);journey.refresh();});
        inject(origin);primary();await(()->NavigationService.running()&&field(journey,"reading")!=null,8000,"multi-stop trip starts");
        inject(end);pause(60);inject(end);pause(60);inject(end);
        expect(NavigationService.running()&&NavigationService.current().waiting,"arrival at stop waits while service remains active");
        expect(((TextView)field(journey,"primary")).getText().toString().equals("Tiếp tục"),"stop shows explicit Continue button");
        expect(NavigationService.current().completed==0&&NavigationService.current().remaining.size()==1,"GPS cannot skip a stop automatically");
        expect(notice(manager).getNotification().actions.length==2,"waiting notification offers Continue and Stop");
        MapDataClient client=(MapDataClient)field(journey,"client");client.setEndpoints(MapDataClient.PHOTON,"https://roadmap-test.invalid/route/v1/driving/");
        primary();await(()->!bool(journey,"routePending")&&bool(journey,"routeError"),25000,"failed next-leg request is explicit");
        expect(NavigationService.current().waiting&&NavigationService.current().remaining.size()==1,"failed next-leg request preserves stop and queue");
        expect(NavigationService.current().route==plan,"failed next-leg request preserves previous route");
        client.setEndpoints(MapDataClient.PHOTON,MapDataClient.OSRM);
        // Seed a genuine captured OSRM fixture in cache for the next-leg transition.
        String coordinates=String.format(java.util.Locale.US,"%.6f,%.6f;%.6f,%.6f",end.longitude,end.latitude,origin.longitude,origin.latitude);
        // Reverse both geometry and maneuvers so this private fixture represents the return leg.
        org.json.JSONObject returning=new org.json.JSONObject(sample);org.json.JSONObject r=returning.getJSONArray("routes").getJSONObject(0);
        org.json.JSONArray geo=r.getJSONObject("geometry").getJSONArray("coordinates"),reverse=new org.json.JSONArray();for(int i=geo.length()-1;i>=0;i--)reverse.put(geo.get(i));r.getJSONObject("geometry").put("coordinates",reverse);
        org.json.JSONArray steps=r.getJSONArray("legs").getJSONObject(0).getJSONArray("steps");steps.getJSONObject(0).getJSONObject("maneuver").put("location",reverse.get(0));steps.getJSONObject(steps.length()-1).getJSONObject("maneuver").put("location",reverse.get(reverse.length()-1));
        String url=MapDataClient.OSRM+coordinates+"?overview=full&geometries=geojson&steps=true&alternatives=false&radiuses=250;250";
        getTargetContext().getSharedPreferences("tx8_map_cache",0).edit().putString(Integer.toHexString(url.hashCode()),new org.json.JSONObject().put("url",url).put("at",System.currentTimeMillis()).put("body",returning.toString()).toString()).commit();
        primary();await(()->!bool(journey,"routePending")&&!NavigationService.current().waiting,8000,"Continue loads next leg only after explicit action");
        expect(NavigationService.current().completed==1&&NavigationService.current().remaining.isEmpty(),"successful continuation consumes exactly one stop");
        expect(NavigationService.current().destination.title().equals("Đích sau điểm dừng"),"next destination is retained with its name");save("Chang-tiep-theo.png");
        ui(()->NavigationService.end(activity));await(()->!NavigationService.running(),8000,"trip cleanup ends location service");
    }
    private void cacheLeg(NavPoint from,NavPoint to,boolean alternatives)throws Exception{
        double meters=NavPoint.distance(from,to);org.json.JSONArray a=new org.json.JSONArray().put(from.longitude).put(from.latitude),b=new org.json.JSONArray().put(to.longitude).put(to.latitude);
        org.json.JSONArray steps=new org.json.JSONArray().put(new org.json.JSONObject().put("distance",meters).put("maneuver",new org.json.JSONObject().put("type","depart").put("location",a))).put(new org.json.JSONObject().put("distance",0).put("maneuver",new org.json.JSONObject().put("type","arrive").put("location",b)));
        org.json.JSONObject route=new org.json.JSONObject().put("distance",meters).put("duration",meters/10).put("geometry",new org.json.JSONObject().put("type","LineString").put("coordinates",new org.json.JSONArray().put(a).put(b))).put("legs",new org.json.JSONArray().put(new org.json.JSONObject().put("steps",steps)));
        String body=new org.json.JSONObject().put("code","Ok").put("routes",new org.json.JSONArray().put(route)).toString();
        String coordinates=String.format(java.util.Locale.US,"%.6f,%.6f;%.6f,%.6f",from.longitude,from.latitude,to.longitude,to.latitude);
        String url=MapDataClient.OSRM+coordinates+"?overview=full&geometries=geojson&steps=true&alternatives="+alternatives+"&radiuses=250;250";
        getTargetContext().getSharedPreferences("tx8_map_cache",0).edit().putString(Integer.toHexString(url.hashCode()),new org.json.JSONObject().put("url",url).put("at",System.currentTimeMillis()).put("body",body).toString()).commit();
    }
    private android.service.notification.StatusBarNotification notice(android.app.NotificationManager manager){for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())if(n.getId()==74)return n;return null;}
    private void primary(){ui(()->((View)field(journey,"primary")).performClick());}
    private void setMapTheme(boolean light){
        ui(()->{getTargetContext().getSharedPreferences("tx8_map",0).edit().putString("map_theme",light?"light":"dark").commit();pane.applyTheme(light);});
    }
    private boolean hasRoute(MapLibreMap map){final boolean[] found={false};ui(()->found[0]=map.getStyle()!=null&&map.getStyle().getSource("mg-home-route")!=null);return found[0];}
    private void pick(NavPoint point){ui(()->call(pane,"pickPlace",new Class<?>[]{NavPoint.class},point));pause(700);}
    private void inject(NavPoint point){inject(point,Float.NaN,Float.NaN);}
    private void inject(NavPoint point,float speed,float bearing){Location l=new Location("journey-test-fixture");l.setLatitude(point.latitude);l.setLongitude(point.longitude);l.setAccuracy(8);if(Float.isFinite(speed))l.setSpeed(speed);if(Float.isFinite(bearing))l.setBearing(bearing);l.setTime(System.currentTimeMillis());l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());ui(()->{if(NavigationService.running()){((android.location.LocationManager)field(service(),"locations")).removeUpdates(service());service().onLocationChanged(l);}else {call(pane,"stopLocations");pane.onLocationChanged(l);}});}
    private void verifyGuidanceCamera(MapLibreMap map, NavPoint start) {
        inject(start,9,355);await(()->nearBearing(map,355),3500,"vehicle bearing rotates the active map");
        inject(start,9,10);pause(350);
        expect(bearingGap(camera(map).bearing,0)<30,"camera uses the short turn across north");
        await(()->nearBearing(map,10),3500,"map settles at the updated vehicle bearing");
        inject(start,0,185);pause(850);
        expect(nearBearing(map,10),"stopped GPS bearing does not spin the map");
        NavPoint east=new NavPoint(start.latitude,start.longitude+.00025,"", "");
        inject(east);await(()->nearBearing(map,90),3500,"movement between fixes supplies missing bearing");
        expect(camera(map).tilt>30,"guidance uses a tilted camera");
        expect(map.getLocationComponent().getRenderMode()==org.maplibre.android.location.modes.RenderMode.GPS,"location arrow uses course over ground");
        ui(()->((View)field(pane,"orientation")).performClick());await(()->nearBearing(map,0),3500,"north-up can be selected during navigation");
        inject(start,9,210);pause(850);expect(nearBearing(map,0),"north-up stays fixed for new samples");
        ui(()->((View)field(pane,"orientation")).performClick());await(()->nearBearing(map,210),3500,"switching back uses latest vehicle heading");
        ui(()->journey.overview());await(()->nearBearing(map,0)&&camera(map).tilt<1,3500,"route overview fits the whole route facing north");
        inject(start,9,270);pause(850);expect(nearBearing(map,0)&&!bool(pane,"following"),"overview stays in place despite new GPS");
        ui(()->((View)field(pane,"locate")).performClick());await(()->nearBearing(map,270)&&bool(pane,"following"),3500,"locate restores the vehicle camera");
        RoutePlan plan=(RoutePlan)field(journey,"route");
        NavPoint ahead=plan.points.get(1);
        float[] pathBearing=new float[2];Location.distanceBetween(start.latitude,start.longitude,ahead.latitude,ahead.longitude,pathBearing);
        inject(start,9,pathBearing[1]);await(()->nearBearing(map,pathBearing[1]),3500,"vehicle arrow aligns with the simulated path");
        save("Dan-duong-theo-huong-xe.png");
    }
    private org.maplibre.android.camera.CameraPosition camera(MapLibreMap map) {
        final org.maplibre.android.camera.CameraPosition[] position={null};ui(()->position[0]=map.getCameraPosition());return position[0];
    }
    private boolean nearBearing(MapLibreMap map,double target){return bearingGap(camera(map).bearing,target)<3;}
    private double bearingGap(double a,double b){return Math.abs((a-b+540)%360-180);}
    private String asset(String name){try(InputStream in=getContext().getAssets().open(name);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}catch(Exception e){throw new RuntimeException(e);}}
    private Object field(Object o,String name){try{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
    private void set(Object o,String name,Object value){try{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}catch(Exception e){throw new RuntimeException(e);}}
    private boolean bool(Object o,String name){return (Boolean)field(o,name);}
    private void call(Object o,String name){call(o,name,new Class<?>[0]);}
    private void call(Object o,String name,Class<?>[] types,Object...args){try{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,args);}catch(Exception e){throw new RuntimeException(e);}}
    private View findClass(View root,Class<?> type){if(type.isInstance(root))return root;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){View v=findClass(((ViewGroup)root).getChildAt(i),type);if(v!=null)return v;}return null;}
    private View findText(View root,String text){if(root instanceof TextView&&text.equals(((TextView)root).getText().toString()))return root;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){View v=findText(((ViewGroup)root).getChildAt(i),text);if(v!=null)return v;}return null;}
    private boolean contains(View root,String text){if(root instanceof TextView&&((TextView)root).getText().toString().contains(text))return true;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)if(contains(((ViewGroup)root).getChildAt(i),text))return true;return false;}
    private void restore(String name,Map<String,?> values){SharedPreferences.Editor e=getTargetContext().getSharedPreferences(name,0).edit().clear();for(Map.Entry<String,?> v:values.entrySet()){Object value=v.getValue();if(value instanceof String)e.putString(v.getKey(),(String)value);else if(value instanceof Boolean)e.putBoolean(v.getKey(),(Boolean)value);else if(value instanceof Float)e.putFloat(v.getKey(),(Float)value);else if(value instanceof Long)e.putLong(v.getKey(),(Long)value);else if(value instanceof Integer)e.putInt(v.getKey(),(Integer)value);}e.commit();}
    private void shell(String cmd){try{android.os.ParcelFileDescriptor p=getUiAutomation().executeShellCommand(cmd);try(FileInputStream in=new FileInputStream(p.getFileDescriptor())){byte[] b=new byte[1024];while(in.read(b)!=-1){}}p.close();}catch(Exception e){throw new RuntimeException(e);}}
    private void save(String name){Bitmap bitmap=getUiAutomation().takeScreenshot();if(bitmap==null)throw new AssertionError("no screenshot");try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}catch(Exception e){throw new RuntimeException(e);}finally{bitmap.recycle();}}
    private interface Condition{boolean ok();}
    private void await(Condition c,long timeout,String message){long end=SystemClock.uptimeMillis()+timeout;while(SystemClock.uptimeMillis()<end){if(c.ok()){checks++;return;}pause(150);}throw new AssertionError(message);}
    private void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private void pause(long ms){SystemClock.sleep(ms);waitForIdleSync();}
    private void ui(Runnable r){runOnMainSync(r);waitForIdleSync();}
}
