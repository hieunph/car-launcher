package vn.tx8.vehicle;

import android.os.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import vn.tx8.vehicle.core.MgHsCanProfile;

/** Exact TX8 CAN module7 IPC. No command/get API and no subscriptions to other vehicles. */
public final class CanWire {
    public interface Receiver {void update(int code,int[] values);}
    public static final String TOOLKIT="com.syu.ipc.IRemoteToolkit",MODULE="com.syu.ipc.IRemoteModule",CALLBACK="com.syu.ipc.IModuleCallback";
    private final IBinder module;private final Binder callback;
    private final Set<Integer> subscriptions=ConcurrentHashMap.newKeySet();private volatile boolean closed;
    public CanWire(IBinder toolkit,int serviceUid,Receiver receiver)throws RemoteException{
        if(!TOOLKIT.equals(toolkit.getInterfaceDescriptor()))throw new SecurityException("Unknown FYT toolkit protocol");
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();IBinder value;
        try{data.writeInterfaceToken(TOOLKIT);data.writeInt(MgHsCanProfile.MODULE);if(!toolkit.transact(1,data,reply,0))throw new RemoteException("CAN module unavailable");reply.readException();value=reply.readStrongBinder();}finally{data.recycle();reply.recycle();}
        if(value==null||!MODULE.equals(value.getInterfaceDescriptor()))throw new SecurityException("Unknown CAN module protocol");module=value;
        callback=new Binder(){
            @Override protected boolean onTransact(int command,Parcel data,Parcel reply,int flags)throws RemoteException{
                if(command==IBinder.INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
                if(command!=1)return super.onTransact(command,data,reply,flags);
                if(Binder.getCallingUid()!=serviceUid)throw new SecurityException("CAN service UID only");
                if(closed)return true;
                data.enforceInterface(CALLBACK);
                if(data.dataAvail()<16||data.dataAvail()>4096)return true;
                int code;int[] values;float[] floats;String[] strings;
                try{code=data.readInt();values=data.createIntArray();floats=data.createFloatArray();strings=data.createStringArray();}catch(RuntimeException malformed){return true;}
                if(data.dataAvail()==0&&MgHsCanProfile.allows(code)&&subscriptions.contains(code)&&values!=null&&values.length==1&&(floats==null||floats.length==0)&&(strings==null||strings.length==0)&&!closed)receiver.update(code,values);
                return true;
            }
        };
    }
    public synchronized void subscribe(int code)throws RemoteException {
        if(!MgHsCanProfile.allows(code))throw new SecurityException("CAN property not in TX8 MG HS read allowlist");
        if(closed)throw new RemoteException("CAN connection closed");
        if(!subscriptions.add(code))return;
        try{change(3,code);}catch(RemoteException|RuntimeException error){subscriptions.remove(code);throw error;}
    }
    public synchronized void unsubscribe(int code)throws RemoteException {
        if(!MgHsCanProfile.allows(code))throw new SecurityException("CAN property not in TX8 MG HS read allowlist");
        if(subscriptions.remove(code))change(4,code);
    }
    public synchronized void close(){closed=true;for(int code:subscriptions.toArray(new Integer[0]))try{unsubscribe(code);}catch(Exception ignored){}subscriptions.clear();}
    private void change(int transaction,int code)throws RemoteException {
        Parcel data=Parcel.obtain();try{data.writeInterfaceToken(MODULE);data.writeStrongBinder(callback);data.writeInt(code);if(transaction==3)data.writeInt(1);if(!module.transact(transaction,data,null,IBinder.FLAG_ONEWAY))throw new RemoteException("CAN subscription unsupported");}finally{data.recycle();}
    }
}
