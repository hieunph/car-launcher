package vn.tx8.vehicle;

import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import vn.tx8.vehicle.core.*;

/** CAN subscriptions and user climate commands through the platform-signed TX8 MainServer. */
public final class FytCanSource implements ServiceConnection {
    private final Context context;private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    // MainServer 26.0817 contains the verified MG HS RZC button decoder.
    private static final long CLIMATE_MAIN_SERVER_VERSION=2126081711L;
    private volatile boolean climateFirmware;
    private volatile boolean stopped;private boolean bound;private int uid,attempt;private volatile int generation;
    private volatile CanWire wire;private volatile long token;private MgHsCanReader reader;
    private final Runnable retry=()->connect();
    private final Runnable bindTimeout=()->{if(!stopped&&bound&&wire==null)lost();};
    public FytCanSource(Context context){this.context=context;}
    public void start(){connect();}
    private void connect(){
        if(stopped||bound)return;
        try{
            PackageManager packages=context.getPackageManager();ApplicationInfo app=packages.getApplicationInfo("com.syu.ms",0);
            if((app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0||app.uid!=1000||packages.checkSignatures("android","com.syu.ms")!=PackageManager.SIGNATURE_MATCH){VehicleData.canStatus="MainServer không khớp firmware TX8";return;}
            climateFirmware=packages.getPackageInfo("com.syu.ms",0).versionCode==CLIMATE_MAIN_SERVER_VERSION;
            uid=app.uid;VehicleData.canStatus="Đang kết nối MainServer TX8";
            Intent intent=new Intent("com.syu.ms.toolkit").setComponent(new ComponentName("com.syu.ms","app.ToolkitService"));
            bound=context.bindService(intent,this,Context.BIND_AUTO_CREATE);
            if(bound)main.postDelayed(bindTimeout,10000);else{VehicleData.canStatus="Dịch vụ CAN chưa sẵn sàng";schedule();}
        }catch(PackageManager.NameNotFoundException error){VehicleData.canStatus="Chưa có MainServer FYT trên thiết bị";}
        catch(SecurityException error){VehicleData.canStatus="Firmware chưa cho phép đọc CAN";}
        catch(RuntimeException error){VehicleData.canStatus="Chưa kết nối được CAN";schedule();}
    }
    boolean climateWritable(){
        return !stopped&&climateFirmware&&wire!=null&&VehicleData.ownsCan(token)&&MgHsCanProfile.matches(VehicleData.canProfile);
    }
    boolean requestClimate(ClimateAction action,Consumer<Boolean> callback){
        if(action==null||!climateWritable()||!action.canAdjust(VehicleData.STORE.get(action.metric,"can")))return false;
        final long session=token, requestedAt=SystemClock.elapsedRealtime();
        final int version=generation, profile=VehicleData.canProfile;
        try{
            worker.execute(()->{
                boolean sent=false;
                synchronized(this){
                    if(SystemClock.elapsedRealtime()-requestedAt<=500&&version==generation&&session==token&&climateWritable()
                        &&profile==reader.profile()&&action.canAdjust(VehicleData.STORE.get(action.metric,"can"))){
                        try{sent=wire.pressClimate(action,profile);}
                        catch(RemoteException|RuntimeException ignored){}
                    }
                }
                final boolean success=sent;
                main.post(()->callback.accept(success));
            });
            return true;
        }catch(RejectedExecutionException ignored){return false;}
    }
    private void schedule(){if(!stopped&&context.getSharedPreferences("tx8_home",0).getBoolean("vehicle_auto_reconnect",true)){main.removeCallbacks(retry);main.postDelayed(retry,Math.min(30000,2000L<<Math.min(4,attempt++)));}}
    private void execute(Runnable action){if(stopped)return;try{worker.execute(action);}catch(RejectedExecutionException ignored){}}
    @Override public synchronized void onServiceConnected(ComponentName name,IBinder binder){
        if(stopped)return;main.removeCallbacks(bindTimeout);final int version=++generation;
        execute(()->{
            final long session;
            synchronized(FytCanSource.this){
                if(stopped||version!=generation)return;
                CanWire previous=wire;wire=null;if(previous!=null)previous.close();VehicleData.endCan(token);
                session=VehicleData.beginCan();token=session;
            }
            reader=new MgHsCanReader(VehicleData.STORE,session,new MgHsCanReader.Listener(){
                public void profile(int id){VehicleData.canProfile(session,id);}
                public void door(int index,int state){VehicleData.canDoor(session,index,state);}
            });
            try{
                CanWire next=new CanWire(binder,uid,(code,data)->execute(()->{if(version==generation&&VehicleData.ownsCan(session))received(code,data[0],session);}));
                if(stopped||version!=generation){next.close();VehicleData.endCan(session);return;}
                wire=next;VehicleData.canStatus="CAN · chờ profile đang chọn trên xe";next.subscribe(MgHsCanProfile.PROFILE);attempt=0;
            }catch(Exception error){VehicleData.endCan(session);if(version==generation){CanWire failed=wire;wire=null;if(failed!=null)failed.close();VehicleData.canStatus="CAN chưa tương thích giao thức TX8";main.post(()->{if(!stopped&&version==generation){unbind();schedule();}});}}
        });
    }
    private void received(int code,int value,long session){
        if(stopped||wire==null||!VehicleData.ownsCan(session))return;
        int previousProfile=reader.profile();
        if(!reader.accept(code,value,SystemClock.elapsedRealtime()))return;
        if(code==MgHsCanProfile.PROFILE){
            if(previousProfile==reader.profile())return;
            boolean supported=MgHsCanProfile.matches(reader.profile());
            VehicleData.canStatus=supported?MgHsCanProfile.label(reader.profile())+" · chờ dữ liệu":MgHsCanProfile.label(reader.profile());
            // Re-register after a profile switch even when both profiles use the same codes.
            // Otherwise an unchanged unit byte may never be sent to the reset reader again.
            for(int property:MgHsCanProfile.CODES)try{wire.unsubscribe(property);if(supported)wire.subscribe(property);}catch(RemoteException error){lost();return;}
        }else VehicleData.canStatus=MgHsCanProfile.label(reader.profile())+" · đang nhận dữ liệu";
    }
    @Override public void onServiceDisconnected(ComponentName name){lost();}
    @Override public void onBindingDied(ComponentName name){lost();}
    @Override public void onNullBinding(ComponentName name){lost();}
    private synchronized void lost(){if(stopped)return;final int version=++generation;CanWire previous=wire;wire=null;VehicleData.endCan(token);VehicleData.canStatus="Mất kết nối CAN";if(previous!=null)execute(previous::close);main.post(()->{if(!stopped&&version==generation){unbind();schedule();}});}
    private void unbind(){if(bound){try{context.unbindService(this);}catch(RuntimeException ignored){}bound=false;}}
    public synchronized void stop(){if(stopped)return;stopped=true;generation++;main.removeCallbacks(retry);main.removeCallbacks(bindTimeout);CanWire previous=wire;wire=null;VehicleData.endCan(token);if(previous!=null)try{worker.execute(previous::close);}catch(RejectedExecutionException ignored){}unbind();worker.shutdown();}
}
