package vn.tx8.map;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import vn.tx8.map.core.*;

/** Owns the active trip, GPS and rerouting independently of any Activity or MapView. */
public final class NavigationService extends Service implements LocationListener {
    private static final int ID=74;
    private static final String STOP="vn.tx8.map.STOP", START="vn.tx8.map.START", CONTINUE="vn.tx8.map.CONTINUE";
    private static NavigationService instance;
    private static Pending pending;
    private static long sequence;
    private static State state;
    private static final List<Listener> listeners=new ArrayList<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LocationManager locations;
    private MapDataClient client;
    private RoutePlan route;
    private NavPoint destination;
    private RouteProgress progress;
    private RouteProgress.Reading reading;
    private Location fix;
    private boolean running,arrived,routePending,routeError,ending,waiting;
    private final List<NavPoint> remaining=new ArrayList<>();private int completed,totalLegs;
    private int offRouteSamples,arrivalSamples,generation;
    private long offRouteSince,lastReroute,lastFixNanos,lastNotice;
    private String error="";
    private MapDataClient.Request request;
    private NavPoint retryStop;
    private final Runnable clock=new Runnable(){public void run(){if(running){publish(false);main.postDelayed(this,5000);}}};

    public interface Listener {void changed(State state);}
    public static void observe(Listener listener){if(!listeners.contains(listener))listeners.add(listener);listener.changed(state);}
    public static void unobserve(Listener listener){listeners.remove(listener);}
    public static State current(){return state;}
    public static boolean running(){return instance!=null&&instance.running;}
    public static void begin(Context context,RoutePlan plan,NavPoint target,Location initial,List<NavPoint> remaining){
        // Geometry never enters Binder's limited transaction buffer.
        long token=++sequence;pending=new Pending(token,plan,target,initial,remaining);
        try{context.startForegroundService(new Intent(context,NavigationService.class).setAction(START).putExtra("token",token));}
        catch(RuntimeException e){pending=null;throw e;}
    }
    public static void end(Context context){pending=null;if(instance!=null)instance.finish(false);else {state=null;emit();context.stopService(new Intent(context,NavigationService.class));}}
    public static void retry(){if(instance!=null)instance.calculate(instance.retryStop);}
    public static boolean addStop(NavPoint point){
        if(instance==null||!instance.running||!instance.ready()||instance.routePending||instance.remaining.size()>=5||point==null)return false;
        if(NavPoint.distance(point,instance.destination)<20)return false;for(NavPoint existing:instance.remaining)if(NavPoint.distance(point,existing)<20)return false;
        instance.calculate(point);return true;
    }
    public static void cancelCalculation(){if(instance!=null){instance.cancelRequest();instance.routeError=false;instance.error="";instance.publish(true);}}
    private static void emit(){for(Listener listener:new ArrayList<>(listeners))listener.changed(state);}
    @Override public void onCreate(){
        super.onCreate();instance=this;locations=getSystemService(LocationManager.class);client=new MapDataClient(getApplicationContext());
        NotificationChannel channel=new NotificationChannel("navigation","Dẫn đường",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);channel.enableVibration(false);getSystemService(NotificationManager.class).createNotificationChannel(channel);
        startForeground(ID,notification("Đang chuẩn bị dẫn đường…"));
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null||STOP.equals(intent.getAction())){finish(false);return START_NOT_STICKY;}
        if(CONTINUE.equals(intent.getAction())){if(running&&waiting)reroute();else if(!running)finish(false);return START_NOT_STICKY;}
        Pending start=pending;
        if(!START.equals(intent.getAction())||start==null||start.token!=intent.getLongExtra("token",-1)){if(!running)finish(false);return START_NOT_STICKY;}
        pending=null;cancelRequest();route=start.plan;destination=start.target;progress=new RouteProgress(route);reading=null;fix=null;
        remaining.clear();remaining.addAll(start.remaining);completed=0;totalLegs=remaining.size()+1;waiting=false;
        running=true;arrived=false;ending=false;routeError=false;arrivalSamples=offRouteSamples=0;lastFixNanos=0;lastReroute=SystemClock.elapsedRealtime();
        publish(true);
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){finish(false);return START_NOT_STICKY;}
        try{
            for(String provider:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER})
                if(locations.getAllProviders().contains(provider))locations.requestLocationUpdates(provider,1000,0,this,Looper.getMainLooper());
        }catch(SecurityException|IllegalArgumentException e){finish(false);return START_NOT_STICKY;}
        if(start.fix!=null)onLocationChanged(start.fix);
        main.removeCallbacks(clock);main.postDelayed(clock,5000);
        // OEM process termination requires the driver to restart from the recent destination.
        return START_NOT_STICKY;
    }
    static boolean precise(Location location){
        if(location==null||!Double.isFinite(location.getLatitude())||!Double.isFinite(location.getLongitude())
            ||Math.abs(location.getLatitude())>90||Math.abs(location.getLongitude())>180||!location.hasAccuracy()
            ||location.getAccuracy()<=0||location.getAccuracy()>50)return false;
        long age=SystemClock.elapsedRealtimeNanos()-location.getElapsedRealtimeNanos();
        return location.getElapsedRealtimeNanos()>0&&age>=0&&age<=15000000000L;
    }
    private boolean ready(){return precise(fix)&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        &&(locations.isProviderEnabled(LocationManager.GPS_PROVIDER)||locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER));}
    @Override public void onLocationChanged(Location location){
        if(!running||!precise(location)||location.getElapsedRealtimeNanos()<=lastFixNanos)return;
        if(fix!=null&&SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<5000000000L&&location.getAccuracy()>Math.max(25,fix.getAccuracy()*3))return;
        fix=new Location(location);lastFixNanos=location.getElapsedRealtimeNanos();
        if(waiting){publish(false);return;}
        reading=progress.update(position(fix),fix.getAccuracy());long now=SystemClock.elapsedRealtime();
        if(reading.arrival){if(++arrivalSamples>=3){if(!remaining.isEmpty()){waiting=true;arrivalSamples=0;cancelRequest();routeError=false;error="";publish(true);}else finish(true);return;}}else arrivalSamples=0;
        if(reading.offRoute){if(offRouteSamples++==0)offRouteSince=now;
            if(offRouteSamples>=3&&now-offRouteSince>=10000&&!routePending&&!routeError&&now-lastReroute>=60000&&MapNetwork.online(this))reroute();
        }else {offRouteSamples=0;if(routeError&&retryStop==null){routeError=false;error="";}}
        publish(false);
    }
    private void reroute(){calculate(null);}
    private void calculate(NavPoint inserted){
        if(!running||!ready()||routePending)return;
        if(!MapNetwork.online(this))return;
        cancelRequest();final int token=generation;final MapDataClient.Request task=new MapDataClient.Request();request=task;
        retryStop=inserted;routePending=true;routeError=false;lastReroute=SystemClock.elapsedRealtime();publish(true);
        final boolean advance=waiting;NavPoint from=position(fix),to=inserted!=null?inserted:(advance?remaining.get(0):destination);
        worker.execute(()->{try{RoutePlan plan=client.route(from,to,task);main.post(()->{
            if(!running||token!=generation||task.cancelled())return;
            if(inserted!=null){if(advance)completed++;else remaining.add(0,destination);destination=inserted;totalLegs++;waiting=false;}
            else if(advance){destination=remaining.remove(0);completed++;waiting=false;}retryStop=null;
            route=plan;progress=new RouteProgress(plan);reading=null;request=null;routePending=false;arrivalSamples=offRouteSamples=0;
            Location latest=fix;lastFixNanos=0;if(precise(latest))onLocationChanged(latest);publish(true);
        });}catch(Exception e){main.post(()->{if(running&&token==generation&&!task.cancelled()){
            request=null;routePending=false;routeError=true;error=inserted==null?"Chưa tính lại được tuyến. Kiểm tra Internet rồi thử lại.":"Chưa thêm được điểm dừng. Đã giữ tuyến cũ; kiểm tra mạng rồi Thử lại.";publish(true);
        }});}});
    }
    private void cancelRequest(){generation++;if(request!=null)request.cancel();request=null;routePending=false;retryStop=null;}
    private void publish(boolean force){
        state=new State(route,destination,reading,ready()?fix:null,running,arrived,routePending,routeError,error,waiting,completed,totalLegs,remaining);emit();
        long now=SystemClock.elapsedRealtime();if(force||now-lastNotice>=5000){lastNotice=now;getSystemService(NotificationManager.class).notify(ID,notification(instruction()));}
    }
    private String instruction(){
        if(!ready())return "Đang chờ GPS chính xác…";
        if(waiting&&!routePending&&!routeError)return "Đã đến điểm dừng · Bấm Tiếp tục để đi chặng sau";
        if(routePending)return "Đang tính lại tuyến…";
        if(routeError)return error;
        return reading!=null&&reading.next!=null?JourneyPanel.distance(reading.nextMeters)+" · "+reading.next.instruction():"Tiếp tục theo tuyến đường";
    }
    private Notification notification(String text){
        PendingIntent open=PendingIntent.getActivity(this,ID,new Intent(this,vn.tx8.home.HomeActivity.class).setAction("vn.tx8.map.OPEN").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,NavigationService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notice=new Notification.Builder(this,"navigation").setSmallIcon(getResources().getIdentifier("mg_logo","drawable",getPackageName()))
            .setContentTitle(destination==null?"MG Home · Dẫn đường":destination.title()).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_NAVIGATION).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"Dừng dẫn đường",stop).build());
        if(waiting){PendingIntent next=PendingIntent.getService(this,75,new Intent(this,NavigationService.class).setAction(CONTINUE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);notice.addAction(new Notification.Action.Builder(null,"Tiếp tục",next).build());}
        return notice.build();
    }
    private void finish(boolean arrival){
        cancelRequest();running=false;arrived=arrival;ending=true;main.removeCallbacks(clock);if(locations!=null)locations.removeUpdates(this);
        if(arrival){routeError=false;error="";publish(false);}else {state=null;emit();}stopForeground(true);stopSelf();
    }
    @Override public void onProviderEnabled(String provider){if(running)publish(true);}
    @Override public void onProviderDisabled(String provider){if(!ready())fix=null;if(running)publish(true);}
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    @Override public void onDestroy(){
        running=false;cancelRequest();main.removeCallbacksAndMessages(null);if(locations!=null)locations.removeUpdates(this);worker.shutdownNow();
        if(instance==this)instance=null;if(!ending){state=null;emit();}stopForeground(true);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
    private static NavPoint position(Location l){return new NavPoint(l.getLatitude(),l.getLongitude(),"Vị trí xe","");}
    private static final class Pending {final long token;final RoutePlan plan;final NavPoint target;final Location fix;final List<NavPoint> remaining;
        Pending(long token,RoutePlan plan,NavPoint target,Location fix,List<NavPoint> remaining){this.remaining=new ArrayList<>(remaining);this.token=token;this.plan=plan;this.target=target;this.fix=fix==null?null:new Location(fix);}}
    public static final class State {
        public final RoutePlan route;public final NavPoint destination;public final RouteProgress.Reading reading;
        private final Location fix;public final boolean running,arrived,pending,error;public final String message;public final boolean waiting;public final int completed,totalLegs;public final List<NavPoint> remaining;
        State(RoutePlan r,NavPoint d,RouteProgress.Reading p,Location f,boolean run,boolean a,boolean pending,boolean e,String m,boolean waiting,int completed,int totalLegs,List<NavPoint> remaining){route=r;destination=d;reading=p;fix=f==null?null:new Location(f);running=run;arrived=a;this.pending=pending;error=e;message=m;this.waiting=waiting;this.completed=completed;this.totalLegs=totalLegs;this.remaining=java.util.Collections.unmodifiableList(new ArrayList<>(remaining));}
        public Location location(){return fix==null?null:new Location(fix);}
    }
}
