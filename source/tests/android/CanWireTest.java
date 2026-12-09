package vn.tx8.vehicle.tests;

import android.os.*;
import java.util.*;
import vn.tx8.vehicle.CanWire;

/** Real Android Parcel/Binder with local fixtures; not a CAN-box hardware test. */
public final class CanWireTest {
    private static int checks;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
    private static final class Module extends Binder {
        IBinder callback;final List<Integer> codes=new ArrayList<>();int transactions;
        Module(){attachInterface(null,CanWire.MODULE);}
        protected boolean onTransact(int command,Parcel data,Parcel reply,int flags)throws RemoteException{
            check(command==3||command==4,"read subscription transaction only");
            check(flags==IBinder.FLAG_ONEWAY,"subscription is one-way");
            data.enforceInterface(CanWire.MODULE);callback=data.readStrongBinder();int code=data.readInt();codes.add(code);transactions++;
            if(command==3)check(data.readInt()==1,"request current property value");
            check(data.dataAvail()==0,"exact subscription parcel shape");return true;
        }
        void emit(int code,int[] values)throws Exception{
            Parcel data=Parcel.obtain();try{data.writeInterfaceToken(CanWire.CALLBACK);data.writeInt(code);data.writeIntArray(values);data.writeFloatArray(null);data.writeStringArray(null);callback.transact(1,data,null,IBinder.FLAG_ONEWAY);}finally{data.recycle();}
        }
    }
    private static final class Toolkit extends Binder {
        final Module module=new Module();
        Toolkit(){attachInterface(null,CanWire.TOOLKIT);}
        protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            check(code==1&&flags==0,"toolkit module lookup contract");data.enforceInterface(CanWire.TOOLKIT);check(data.readInt()==7&&data.dataAvail()==0,"CAN module 7 only");reply.writeNoException();reply.writeStrongBinder(module);return true;
        }
    }
    public static void main(String[] args)throws Exception{
        Toolkit toolkit=new Toolkit();final int[] count={0},last={-1};
        CanWire wire=new CanWire(toolkit,android.os.Process.myUid(),(code,values)->{count[0]++;last[0]=values[0];});
        wire.subscribe(1000);toolkit.module.emit(1000,new int[]{852241});check(count[0]==1&&last[0]==852241,"profile callback decoded");
        wire.subscribe(160);toolkit.module.emit(160,new int[]{24});check(count[0]==2&&last[0]==24,"tire callback decoded");
        toolkit.module.emit(160,null);toolkit.module.emit(160,new int[0]);toolkit.module.emit(160,new int[513]);toolkit.module.emit(1200,new int[]{1});check(count[0]==2,"invalid callback payload ignored");
        int before=toolkit.module.transactions;boolean blocked=false;try{wire.subscribe(999);}catch(SecurityException expected){blocked=true;}check(blocked&&toolkit.module.transactions==before,"unknown property rejected before Binder IO");
        wire.unsubscribe(160);check(toolkit.module.codes.equals(Arrays.asList(1000,160,160)),"unsubscribe uses same property and callback");
        Toolkit untrusted=new Toolkit();CanWire protectedWire=new CanWire(untrusted,android.os.Process.myUid()+1,(c,v)->{throw new AssertionError("Untrusted callback delivered");});protectedWire.subscribe(1000);blocked=false;try{untrusted.module.emit(1000,new int[]{852241});}catch(SecurityException expected){blocked=true;}check(blocked,"callback caller UID enforced");
        Binder wrong=new Binder();wrong.attachInterface(null,"unknown.protocol");blocked=false;try{new CanWire(wrong,android.os.Process.myUid(),(c,v)->{});}catch(SecurityException expected){blocked=true;}check(blocked,"unknown toolkit descriptor rejected");
        System.out.println("CAN_BINDER_CONTRACT_PASS checks="+checks+" (local Android fixtures; no vehicle hardware)");
    }
}
