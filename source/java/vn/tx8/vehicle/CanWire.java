package vn.tx8.vehicle;

import android.os.*;

/** Minimal read-only FYT Binder wire client. There is intentionally no module cmd/get API. */
public final class CanWire {
    public interface Receiver {void update(int code,int[] values);}
    public static final String TOOLKIT="com.syu.ipc.IRemoteToolkit",MODULE="com.syu.ipc.IRemoteModule",CALLBACK="com.syu.ipc.IModuleCallback";
    private final IBinder module;private final Binder callback;
    public CanWire(IBinder toolkit,int serviceUid,Receiver receiver)throws RemoteException{
        if(!TOOLKIT.equals(toolkit.getInterfaceDescriptor()))throw new SecurityException("Unknown FYT toolkit protocol");
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();IBinder value;
        try{data.writeInterfaceToken(TOOLKIT);data.writeInt(7);if(!toolkit.transact(1,data,reply,0))throw new RemoteException("CAN module unavailable");reply.readException();value=reply.readStrongBinder();}finally{data.recycle();reply.recycle();}
        if(value==null||!MODULE.equals(value.getInterfaceDescriptor()))throw new SecurityException("Unknown CAN module protocol");module=value;
        callback=new Binder(){
            @Override protected boolean onTransact(int command,Parcel data,Parcel reply,int flags)throws RemoteException{
                if(command==IBinder.INTERFACE_TRANSACTION){if(reply!=null)reply.writeString(CALLBACK);return true;}
                if(command!=1)return super.onTransact(command,data,reply,flags);
                if(Binder.getCallingUid()!=serviceUid)throw new SecurityException("CAN service UID only");data.enforceInterface(CALLBACK);int code=data.readInt();int[] values=data.createIntArray();
                if(code>=0&&code<1200&&values!=null&&values.length>0&&values.length<=512)receiver.update(code,values);return true;
            }
        };
    }
    public void subscribe(int code)throws RemoteException {change(3,code);}
    public void unsubscribe(int code)throws RemoteException {change(4,code);}
    private void change(int transaction,int code)throws RemoteException {
        if(code!=1000){boolean allowed=false;for(int value:vn.tx8.vehicle.core.MgHsCanProfile.CODES)if(value==code)allowed=true;if(!allowed)throw new SecurityException("CAN property not in read allowlist");}
        Parcel data=Parcel.obtain();try{data.writeInterfaceToken(MODULE);data.writeStrongBinder(callback);data.writeInt(code);if(transaction==3)data.writeInt(1);if(!module.transact(transaction,data,null,IBinder.FLAG_ONEWAY))throw new RemoteException("CAN subscription unsupported");}finally{data.recycle();}
    }
}
