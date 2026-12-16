package vn.tx8.vehicle.tests;

import android.os.*;
import java.util.*;
import vn.tx8.vehicle.CanWire;
import vn.tx8.vehicle.core.ClimateAction;

/** Actual Android Parcel/Binder, with the wire shape found in the TX8 APKs. */
public final class CanWireTest {
    private static int checks;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    private static final class Module extends Binder {
        IBinder callback;final List<Integer> codes=new ArrayList<>();final List<int[]> climate=new ArrayList<>();int transactions;
        Module(){attachInterface(null,CanWire.MODULE);}
        protected boolean onTransact(int command,Parcel data,Parcel reply,int flags)throws RemoteException{
            check(flags==IBinder.FLAG_ONEWAY,"climate and subscriptions are one-way");
            data.enforceInterface(CanWire.MODULE);
            if(command==1){
                check(data.readInt()==5,"stock HVAC command 5");
                int[] button=data.createIntArray();
                check(button.length==2&&data.createFloatArray()==null&&data.createStringArray()==null&&data.dataAvail()==0,"exact stock HVAC payload");
                climate.add(button);
                return true;
            }
            check(command==3||command==4,"subscription transaction");
            callback=data.readStrongBinder();int code=data.readInt();codes.add(code);transactions++;
            if(command==3)check(data.readInt()==1,"request current scalar");check(data.dataAvail()==0,"exact TX8 register parcel");return true;
        }
        void emit(int code,int[] values)throws Exception{emit(code,values,null,null,false);}
        void emit(int code,int[] values,float[] floats,String[] strings,boolean tail)throws Exception{
            Parcel data=Parcel.obtain();try{data.writeInterfaceToken(CanWire.CALLBACK);data.writeInt(code);data.writeIntArray(values);data.writeFloatArray(floats);data.writeStringArray(strings);if(tail)data.writeInt(77);callback.transact(1,data,null,IBinder.FLAG_ONEWAY);}finally{data.recycle();}
        }
    }
    private static final class Toolkit extends Binder {
        final Module module=new Module();
        Toolkit(){attachInterface(null,CanWire.TOOLKIT);}
        protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            check(code==1&&flags==0,"toolkit synchronous lookup");data.enforceInterface(CanWire.TOOLKIT);check(data.readInt()==7&&data.dataAvail()==0,"CAN module7 only");reply.writeNoException();reply.writeStrongBinder(module);return true;
        }
    }
    public static void main(String[] args)throws Exception{
        Toolkit toolkit=new Toolkit();final int[] count={0},last={-1};
        CanWire wire=new CanWire(toolkit,android.os.Process.myUid(),(code,values)->{count[0]++;last[0]=values[0];});
        check(!wire.pressClimate(ClimateAction.TOGGLE_AC,852241)&&toolkit.module.climate.isEmpty(),"control requires a profile callback");
        wire.subscribe(1000);toolkit.module.emit(1000,new int[]{852241});check(count[0]==1&&last[0]==852241,"profile callback");
        wire.subscribe(160);toolkit.module.emit(160,new int[]{24});check(count[0]==2&&last[0]==24,"pressure scalar");
        wire.subscribe(164);toolkit.module.emit(164,new int[]{85});check(count[0]==3&&last[0]==85,"temperature scalar");
        wire.subscribe(168);toolkit.module.emit(168,new int[]{1});check(count[0]==4&&last[0]==1,"tire alarm scalar");
        wire.subscribe(27);toolkit.module.emit(27,new int[]{-2});check(count[0]==5&&last[0]==-2,"signed AC setpoint scalar");
        int[][] expectedButtons={{1,2},{1,1},{21,2},{21,1},{4,2},{4,1},{8,1}};
        for(ClimateAction action:ClimateAction.values())check(wire.pressClimate(action,852241),"dispatch "+action);
        check(toolkit.module.climate.size()==expectedButtons.length*2,"one press and one release per tap");
        for(int i=0;i<expectedButtons.length;i++){
            check(Arrays.equals(toolkit.module.climate.get(i*2),expectedButtons[i]),"stock press "+i);
            check(Arrays.equals(toolkit.module.climate.get(i*2+1),new int[]{expectedButtons[i][0],0}),"stock release "+i);
        }
        check(!wire.pressClimate(ClimateAction.FAN_UP,1048849),"different active profile cannot write");
        int before=toolkit.module.transactions;wire.subscribe(164);check(toolkit.module.transactions==before,"duplicate subscription is idempotent");
        toolkit.module.emit(160,null);toolkit.module.emit(160,new int[0]);toolkit.module.emit(160,new int[2]);toolkit.module.emit(160,new int[513]);toolkit.module.emit(1200,new int[]{1});
        toolkit.module.emit(160,new int[]{24},new float[]{1},null,false);toolkit.module.emit(160,new int[]{24},null,new String[]{"wrong shape"},false);toolkit.module.emit(160,new int[]{24},null,null,true);
        toolkit.module.emit(161,new int[]{25});toolkit.module.emit(0,new int[]{1});check(count[0]==5,"malformed, unsolicited and unconfirmed fields ignored");
        for(int code:new int[]{0,10,22,29,999}){boolean blocked=false;try{wire.subscribe(code);}catch(SecurityException expected){blocked=true;}check(blocked,"unconfirmed subscription rejected "+code);}
        wire.unsubscribe(160);toolkit.module.emit(160,new int[]{27});check(count[0]==5,"late callback after unsubscribe ignored");
        wire.close();toolkit.module.emit(164,new int[]{90});check(count[0]==5,"closed connection ignores callbacks");
        check(!wire.pressClimate(ClimateAction.TOGGLE_AC,852241),"closed connection cannot write");before=toolkit.module.transactions;wire.close();check(toolkit.module.transactions==before,"close idempotent");
        boolean blocked=false;try{wire.subscribe(1000);}catch(RemoteException expected){blocked=true;}check(blocked,"closed connection cannot register again");
        Toolkit untrusted=new Toolkit();CanWire protectedWire=new CanWire(untrusted,android.os.Process.myUid()+1,(c,v)->{throw new AssertionError("Untrusted callback delivered");});protectedWire.subscribe(1000);blocked=false;try{untrusted.module.emit(1000,new int[]{852241});}catch(SecurityException expected){blocked=true;}check(blocked,"callback UID checked");protectedWire.close();
        Binder wrong=new Binder();wrong.attachInterface(null,"unknown.protocol");blocked=false;try{new CanWire(wrong,android.os.Process.myUid(),(c,v)->{});}catch(SecurityException expected){blocked=true;}check(blocked,"wrong toolkit descriptor rejected");
        System.out.println("CAN_BINDER_CONTRACT_PASS checks="+checks+" (Android fixtures; no live CAN hardware)");
    }
}
