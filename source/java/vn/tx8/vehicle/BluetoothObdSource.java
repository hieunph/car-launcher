package vn.tx8.vehicle;

import android.bluetooth.*;
import android.content.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import vn.tx8.vehicle.core.*;

/** Android Classic RFCOMM/SPP. Pairing belongs to Android; no scans or PIN guessing. */
public final class BluetoothObdSource {
    public static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService timeout=Executors.newSingleThreadScheduledExecutor();
    private volatile boolean stopped;private volatile BluetoothSocket socket;private long token;
    public BluetoothObdSource(Context context){prefs=context.getSharedPreferences("tx8_home",0);}
    public static boolean candidate(String name){if(name==null)return false;String n=name.toLowerCase(Locale.ROOT);return n.contains("obd")||n.contains("elm327")||n.contains("vgate")||n.contains("vlink");}
    public void start(){token=VehicleData.beginObd();worker.execute(this::run);}
    @SuppressWarnings("deprecation") private void run(){
        int failures=0;
        while(active()&&!Thread.currentThread().isInterrupted()){
            VehicleData.obdState(token,false,Collections.emptySet());
            try{
                BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
                if(adapter==null){VehicleData.obdStatus="Thiết bị chưa có Bluetooth Android SPP";return;}
                if(!adapter.isEnabled()){VehicleData.obdStatus="Chờ bật Bluetooth Android";sleep(3000);continue;}
                Set<BluetoothDevice> bonded=adapter.getBondedDevices();String saved=prefs.getString("obd_device","");BluetoothDevice chosen=null;int candidates=0;
                for(BluetoothDevice d:bonded){if(!saved.isEmpty()){if(saved.equals(d.getAddress()))chosen=d;}else if(d.getType()!=BluetoothDevice.DEVICE_TYPE_LE&&candidate(d.getName())){chosen=d;candidates++;}}
                if(saved.isEmpty()&&candidates>1){VehicleData.obdStatus="Có nhiều bộ OBD · chọn trong Cài đặt";sleep(3000);continue;}
                if(chosen==null){VehicleData.obdStatus=saved.isEmpty()?"Chờ ghép đôi ELM327 Bluetooth SPP":"Chờ bộ OBD đã chọn được ghép đôi";sleep(3000);continue;}
                if(chosen.getType()==BluetoothDevice.DEVICE_TYPE_LE){VehicleData.obdStatus="Bộ đã chọn chỉ có BLE · cần profile GATT riêng";sleep(10000);continue;}
                if(saved.isEmpty())prefs.edit().putString("obd_device",chosen.getAddress()).apply();
                VehicleData.obdStatus="Đang kết nối ELM327";
                final BluetoothSocket current=chosen.createRfcommSocketToServiceRecord(SPP);socket=current;
                ScheduledFuture<?> connectTimeout=timeout.schedule(()->close(current),10,TimeUnit.SECONDS);
                try{current.connect();}finally{connectTimeout.cancel(false);}
                if(!active()){close(current);return;}
                ElmSession.Port port=new ElmSession.Port(){public InputStream input()throws IOException{return current.getInputStream();}public OutputStream output()throws IOException{return current.getOutputStream();}public void close(){BluetoothObdSource.close(current);}};
                ElmSession elm=new ElmSession(port,1800);VehicleData.obdStatus="Đang nhận diện ECU qua OBD";
                Set<Integer> supported=elm.initialize();if(!active())return;
                Set<Metric> metrics=new HashSet<>();for(int pid:supported)metrics.add(ElmProtocol.PIDS.get(pid));VehicleData.obdState(token,true,Collections.unmodifiableSet(metrics));
                failures=0;VehicleData.obdStatus=supported.isEmpty()?"OBD đã kết nối · ECU chưa công bố PID đang hỗ trợ":"OBD đã kết nối · đang đọc ECU";
                List<Integer> slow=new ArrayList<>();for(int pid:supported)if(pid!=0x0C&&pid!=0x0D)slow.add(pid);Collections.sort(slow);int cycle=0,misses=0;
                while(active()&&!Thread.currentThread().isInterrupted()){
                    long began=System.nanoTime();List<Integer> requests=new ArrayList<>();if(supported.contains(0x0D))requests.add(0x0D);if(supported.contains(0x0C))requests.add(0x0C);if(!slow.isEmpty())requests.add(slow.get(cycle%slow.size()));
                    for(int pid:requests){String reply=elm.command(ElmProtocol.request(pid));Double value=ElmProtocol.decode(reply,pid);Metric metric=ElmProtocol.PIDS.get(pid);if(value==null){VehicleData.STORE.invalidate(TelemetryStore.Source.OBD,metric,token);misses++;}else{VehicleData.STORE.put(TelemetryStore.Source.OBD,metric,value,token);misses=0;}if(misses>=6)throw new IOException("ECU no longer responding");}
                    if(!supported.contains(0x42)&&cycle%4==0){Double voltage=ElmProtocol.adapterVoltage(elm.command("ATRV"));if(voltage!=null)VehicleData.STORE.put(TelemetryStore.Source.OBD,Metric.ADAPTER_VOLTAGE,voltage,token);else VehicleData.STORE.invalidate(TelemetryStore.Source.OBD,Metric.ADAPTER_VOLTAGE,token);}
                    cycle++;long delay=500-(System.nanoTime()-began)/1000000L;if(delay>0)sleep(delay);
                }
            }catch(SecurityException e){VehicleData.obdStatus="Cần cho phép Bluetooth trong Cài đặt";return;}
            catch(InterruptedException e){Thread.currentThread().interrupt();return;}
            catch(IOException|RuntimeException e){VehicleData.obdState(token,false,Collections.emptySet());close(socket);socket=null;if(active()){if(!prefs.getBoolean("vehicle_auto_reconnect",true)){VehicleData.obdStatus="OBD mất kết nối · nhấn Kết nối lại để thử";return;}long delay=Math.min(30000,2000L<<Math.min(4,failures++));VehicleData.obdStatus="OBD/ECU chưa phản hồi · thử lại sau "+delay/1000+" giây";try{sleep(delay);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();return;}}}
            finally{close(socket);socket=null;VehicleData.obdState(token,false,Collections.emptySet());}
        }
    }
    private boolean active(){return !stopped&&VehicleData.STORE.owns(TelemetryStore.Source.OBD,token);}
    private void sleep(long ms)throws InterruptedException{long end=System.nanoTime()+ms*1000000L;while(!stopped&&System.nanoTime()<end)Thread.sleep(Math.min(200,Math.max(1,(end-System.nanoTime())/1000000L)));if(stopped)throw new InterruptedException();}
    private static void close(BluetoothSocket value){if(value!=null)try{value.close();}catch(IOException ignored){}}
    public void stop(){stopped=true;close(socket);worker.shutdownNow();timeout.shutdownNow();VehicleData.endObd(token);}
}
