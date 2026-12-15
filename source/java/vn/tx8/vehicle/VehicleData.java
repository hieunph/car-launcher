package vn.tx8.vehicle;

import android.os.SystemClock;
import vn.tx8.vehicle.core.*;

/** Application-local state. No exported broadcasts, files of measurements or network upload. */
public final class VehicleData {
    public static final TelemetryStore STORE=new TelemetryStore(SystemClock::elapsedRealtime);
    public static volatile String canStatus="Chưa kiểm tra CAN",obdStatus="Chưa kiểm tra OBD";
    public static volatile int canProfile;
    public static volatile boolean running;
    public static volatile boolean obdConnected;
    public static volatile java.util.Set<Metric> obdSupported=java.util.Collections.emptySet();
    private static final int[] doors={-1,-1,-1,-1,-1,-1};private static final long[] doorTime=new long[6];
    private VehicleData(){}
    public static synchronized long beginCan(){clearCan();return STORE.begin(TelemetryStore.Source.CAN);}
    public static synchronized boolean ownsCan(long token){return STORE.owns(TelemetryStore.Source.CAN,token);}
    public static synchronized void canProfile(long token,int profile){if(!ownsCan(token))return;canProfile=profile;java.util.Arrays.fill(doors,-1);java.util.Arrays.fill(doorTime,0);}
    public static synchronized void canDoor(long token,int index,int value){if(ownsCan(token))door(index,value);}
    public static synchronized void endCan(long token){if(!ownsCan(token))return;clearCan();STORE.end(TelemetryStore.Source.CAN,token);}
    public static String doorSource(int index){return index==0?"CAN capo chưa xác nhận":"CAN · "+(index==5?"cốp":"cửa");}
    public static synchronized MetricReadout readout(Metric metric,String mode){return MetricReadout.of(metric,mode,STORE.inspect(metric,mode),MgHsCanProfile.supports(metric),obdSupported);}
    public static synchronized long beginObd(){long token=STORE.begin(TelemetryStore.Source.OBD);obdConnected=false;obdSupported=java.util.Collections.emptySet();return token;}
    public static synchronized void obdState(long token,boolean connected,java.util.Set<Metric> supported){if(!STORE.owns(TelemetryStore.Source.OBD,token))return;STORE.setOnline(TelemetryStore.Source.OBD,connected,token);obdConnected=connected;obdSupported=connected?supported:java.util.Collections.emptySet();}
    public static synchronized void endObd(long token){if(!STORE.owns(TelemetryStore.Source.OBD,token))return;obdConnected=false;obdSupported=java.util.Collections.emptySet();STORE.end(TelemetryStore.Source.OBD,token);}
    public static synchronized void door(int index,int value){if(MgHsCanProfile.supportsDoor(index)){doors[index]=(value==0||value==1)?value:-1;doorTime[index]=SystemClock.elapsedRealtime();}}
    public static synchronized int doorState(int index,String mode){long now=SystemClock.elapsedRealtime();if(!MgHsCanProfile.supportsDoor(index)||"obd".equals(mode)||"off".equals(mode)||doors[index]<0||now<doorTime[index]||now-doorTime[index]>120000)return -1;return doors[index];}
    public static synchronized void clearCan(){canProfile=0;java.util.Arrays.fill(doors,-1);java.util.Arrays.fill(doorTime,0);STORE.setOnline(TelemetryStore.Source.CAN,false);}
    public static synchronized String doors(){String[] names={"Nắp capo","Trước trái","Trước phải","Sau trái","Sau phải","Cốp"};StringBuilder out=new StringBuilder();long now=SystemClock.elapsedRealtime();for(int i=0;i<6;i++){if(i>0)out.append(" · ");out.append(names[i]).append(": ");out.append(i==0?"CAN chưa xác nhận":doors[i]<0||now<doorTime[i]||now-doorTime[i]>120000?"—":doors[i]==1?"Mở":"Đóng");}return out.toString();}
}
