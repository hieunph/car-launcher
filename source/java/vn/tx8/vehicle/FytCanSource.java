package vn.tx8.vehicle;

import android.content.*;
import android.content.pm.ApplicationInfo;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import vn.tx8.vehicle.core.*;

/** Passive subscriptions to the installed FYT CAN service. Does not configure or command the car. */
public final class FytCanSource implements ServiceConnection {
    private final Context context;private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean stopped;private boolean bound;private int uid,attempt;private volatile int generation;private volatile CanWire wire;
    private final Set<Integer> subscribed=new HashSet<>();private int unit=-1;
    private final int[] raw={-1,-1,-1,-1};private final long[] times=new long[4];
    private final Runnable retry=()->connect();
    private final Runnable bindTimeout=()->{if(!stopped&&bound&&wire==null)lost();};
    public FytCanSource(Context context){this.context=context;}
    public void start(){connect();}
    private void connect(){
        if(stopped||bound)return;
        try{
            ApplicationInfo app=context.getPackageManager().getApplicationInfo("com.syu.ms",0);
            if((app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0){VehicleData.canStatus="Bỏ qua dịch vụ CAN không thuộc firmware";return;}uid=app.uid;
            VehicleData.canStatus="Đang kết nối dịch vụ CAN TX8";
            Intent intent=new Intent("com.syu.ms.toolkit").setComponent(new ComponentName("com.syu.ms","app.ToolkitService"));
            bound=context.bindService(intent,this,Context.BIND_AUTO_CREATE);
            if(bound)main.postDelayed(bindTimeout,10000);
            if(!bound){VehicleData.canStatus="Dịch vụ CAN chưa sẵn sàng";schedule();}
        }catch(android.content.pm.PackageManager.NameNotFoundException e){VehicleData.canStatus="Chưa có dịch vụ CAN FYT trên thiết bị này";}
        catch(SecurityException e){VehicleData.canStatus="Firmware chưa cho phép đọc CAN từ launcher";}
        catch(RuntimeException e){VehicleData.canStatus="Chưa kết nối được CAN";schedule();}
    }
    private void schedule(){if(!stopped&&context.getSharedPreferences("tx8_home",0).getBoolean("vehicle_auto_reconnect",true)){main.removeCallbacks(retry);main.postDelayed(retry,Math.min(30000,2000L<<Math.min(4,attempt++)));}}
    @Override public void onServiceConnected(ComponentName name,IBinder binder){
        if(stopped)return;
        main.removeCallbacks(bindTimeout);
        final int version=++generation;
        worker.execute(()->{try{if(stopped||version!=generation)return;CanWire next=new CanWire(binder,uid,(code,data)->{if(version==generation)received(code,data);});synchronized(this){if(stopped||version!=generation)return;wire=next;subscribed.clear();subscribed.add(1000);VehicleData.canStatus="Đã kết nối FYT · chờ cấu hình CAN";}next.subscribe(1000);attempt=0;}catch(Exception e){synchronized(this){if(stopped||version!=generation)return;wire=null;VehicleData.canStatus="CAN chưa tương thích giao diện đọc";}main.post(()->{unbind();schedule();});}});
    }
    private synchronized void received(int code,int[] data){
        if(stopped||wire==null)return;
        if(code==1000){
            int id=data[0];if(id==VehicleData.canProfile)return;
            VehicleData.clearCan();VehicleData.canProfile=id;unit=-1;Arrays.fill(raw,-1);Arrays.fill(times,0);
            if(!MgHsCanProfile.matches(id)){VehicleData.canStatus="Đã kết nối CAN · chưa có profile tương thích ("+id+")";return;}
            VehicleData.STORE.setOnline(TelemetryStore.Source.CAN,true);VehicleData.canStatus="CAN MG HS · đã nhận cấu hình, chờ bản tin";
            worker.execute(()->{CanWire current=wire;if(current==null)return;for(int property:MgHsCanProfile.CODES)try{if(subscribed.add(property))current.subscribe(property);}catch(RemoteException ignored){VehicleData.canStatus="Mất đăng ký dữ liệu CAN";}});return;
        }
        if(!MgHsCanProfile.matches(VehicleData.canProfile))return;
        VehicleData.canStatus="CAN MG HS · đang nhận bản tin";
        if(code>=0&&code<6){VehicleData.door(code,data[0]);return;}
        Metric[] tires={Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR};
        if(code==172){int next=data[0];if(next<0||next>2){unit=-1;for(Metric m:tires)VehicleData.STORE.invalidate(TelemetryStore.Source.CAN,m);return;}
            if(unit>=0&&unit!=next){Arrays.fill(raw,-1);for(Metric m:tires)VehicleData.STORE.invalidate(TelemetryStore.Source.CAN,m);}unit=next;
            for(int i=0;i<4;i++)publish(i,tires[i]);
        }else if(code>=160&&code<=163){int i=code-160;raw[i]=data[0];times[i]=SystemClock.elapsedRealtime();publish(i,tires[i]);}
    }
    private void publish(int i,Metric metric){Double pressure=MgHsCanProfile.tireKpa(raw[i],unit);if(pressure==null)VehicleData.STORE.invalidate(TelemetryStore.Source.CAN,metric);else VehicleData.STORE.putAt(TelemetryStore.Source.CAN,metric,pressure,times[i]);}
    @Override public void onServiceDisconnected(ComponentName name){lost();}
    @Override public void onBindingDied(ComponentName name){lost();}
    @Override public void onNullBinding(ComponentName name){lost();}
    private synchronized void lost(){if(stopped)return;generation++;wire=null;VehicleData.clearCan();VehicleData.canStatus="Mất kết nối CAN";main.post(()->{unbind();schedule();});}
    private void unbind(){if(bound){try{context.unbindService(this);}catch(RuntimeException ignored){}bound=false;}}
    public synchronized void stop(){if(stopped)return;stopped=true;generation++;main.removeCallbacks(retry);main.removeCallbacks(bindTimeout);CanWire current=wire;wire=null;VehicleData.clearCan();if(current!=null)worker.execute(()->{for(int code:new ArrayList<>(subscribed))try{current.unsubscribe(code);}catch(Exception ignored){}});unbind();worker.shutdown();}
}
