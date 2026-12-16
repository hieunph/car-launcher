package vn.tx8.check;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Exercise Android Parcel/Binder and the actual ZIP exporter with an isolated fixture. */
public final class CanDiagnosticsTest {
    private static int checks;
    private static void check(boolean ok,String message) {
        if(!ok) throw new AssertionError(message);
        checks++;
    }

    private static final class Module extends Binder {
        final Map<IBinder,Integer> flags = new HashMap<>();
        IBinder recent;
        int unregisters;
        Module() { attachInterface(null,CanProbe.MODULE); }
        @Override protected boolean onTransact(int operation,Parcel data,Parcel reply,int mode) {
            check(operation==3||operation==4,"Only subscription transactions reach the CAN module");
            check(mode==IBinder.FLAG_ONEWAY,"FYT subscriptions use one-way IPC");
            data.enforceInterface(CanProbe.MODULE);
            recent=data.readStrongBinder();
            data.readInt();
            if(operation==3)flags.put(recent,data.readInt());else unregisters++;
            check(data.dataAvail()==0,"Exact subscription parcel");
            return true;
        }
        void emit(IBinder callback,int code,int[] ints,float[] floats,String[] texts,boolean trailing) throws Exception {
            Parcel data=Parcel.obtain();
            try {
                data.writeInterfaceToken(CanProbe.CALLBACK);
                data.writeInt(code);data.writeIntArray(ints);data.writeFloatArray(floats);data.writeStringArray(texts);
                if(trailing)data.writeInt(0);
                callback.transact(1,data,null,IBinder.FLAG_ONEWAY);
            }finally{data.recycle();}
        }
    }

    private static final class Toolkit extends Binder {
        final Module module = new Module();
        Toolkit() { attachInterface(null,CanProbe.TOOLKIT); }
        @Override protected boolean onTransact(int operation,Parcel data,Parcel reply,int flags) {
            check(operation==1&&flags==0,"Toolkit lookup only");
            data.enforceInterface(CanProbe.TOOLKIT);
            check(data.readInt()==7&&data.dataAvail()==0,"CAN module lookup");
            reply.writeNoException();
            reply.writeStrongBinder(module);
            return true;
        }
    }

    public static void main(String[] args) throws Exception {
        Toolkit toolkit = new Toolkit();
        IBinder module = CanProbe.findModule(toolkit,7);
        CaptureLog log = new CaptureLog();
        log.plan(2126081711,1200);
        CanProbe.Channel snapshot = new CanProbe.Channel(module,Process.myUid(),7,true,log);
        CanProbe.Channel live = new CanProbe.Channel(module,Process.myUid(),7,false,log);
        snapshot.subscribe(1000);
        IBinder before = toolkit.module.recent;
        snapshot.subscribe(1005);
        check(toolkit.module.flags.get(before)==1,"Snapshot requests cached value");
        toolkit.module.emit(before,1000,new int[]{852241},null,null,false);
        toolkit.module.emit(before,1005,null,null,new String[]{"SAIC-RZ-07-0122-B1"},false);
        check(log.profile()==852241,"Profile captured");
        live.subscribe(27);
        IBinder after = toolkit.module.recent;
        live.subscribe(188);
        check(toolkit.module.flags.get(after)==0,"Observation subscription does not request initial value");
        toolkit.module.emit(after,27,new int[]{20},null,null,false);
        log.ready();
        log.mark("Điều hòa");
        toolkit.module.emit(after,27,new int[]{21},new float[]{Float.NaN,22.2f},null,false);
        toolkit.module.emit(after,27,new int[]{22},null,null,false);
        toolkit.module.emit(after,188,new int[]{2,80},null,new String[]{"private-text"},false);
        toolkit.module.emit(after,27,new int[]{98},null,null,true);
        toolkit.module.emit(after,800,new int[]{99},null,null,false);
        live.close();
        snapshot.close();
        check(toolkit.module.unregisters==4,"Close unregisters every active code");
        toolkit.module.emit(after,27,new int[]{97},null,null,false);
        log.finish("Complete");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        log.write(buffer,"Firmware fixture");
        Map<String,String> zip=new HashMap<>();
        try(ZipInputStream stream=new ZipInputStream(new ByteArrayInputStream(buffer.toByteArray()),StandardCharsets.UTF_8)){
            for(ZipEntry entry;(entry=stream.getNextEntry())!=null;){
                ByteArrayOutputStream content=new ByteArrayOutputStream();
                byte[] chunk=new byte[512];
                for(int read;(read=stream.read(chunk))!=-1;)content.write(chunk,0,read);
                zip.put(entry.getName(),content.toString("UTF-8"));
            }
        }
        check(zip.size()==4&&"Firmware fixture".equals(zip.get("firmware.txt")),"Four export entries");
        JSONObject summary=new JSONObject(zip.get("can-summary.json"));
        check(summary.getInt("snapshot_count")==2&&summary.getInt("observation_count")==3,"Setup and initial values are counted separately");
        check(summary.getInt("can_scan_end_exclusive")==1200,"Coverage is exported");
        check(summary.getJSONArray("markers").length()==1&&summary.getJSONArray("markers").getJSONObject(0).getString("label").equals("Điều hòa"),"Recorded marker");
        String events=zip.get("can-events.jsonl");
        check(events.contains("snapshot_channel")&&events.contains("observation")&&events.contains("setup"),"Trace separates phases");
        check(events.contains("SAIC-RZ-07-0122-B1")&&events.contains("omitted_string_count")&&!events.contains("private-text"),"Version preserved while unrelated string is redacted");
        check(!events.contains("[97]")&&!events.contains("[98]")&&!events.contains("[99]"),"Late, malformed and unsolicited callbacks ignored");
        check(events.split("\n").length==6,"Correct recorded event count");
        System.out.println("TX8_CAN_DIAGNOSTICS_PASS checks="+checks+" (isolated Binder fixture)");
    }
}
