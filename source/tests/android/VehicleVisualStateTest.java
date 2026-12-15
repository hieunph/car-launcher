package vn.tx8.vehicle.tests;

import vn.tx8.vehicle.VehicleData;
import vn.tx8.vehicle.core.Metric;
import vn.tx8.vehicle.core.TelemetryStore;

/** Isolated application state, never the launcher's live state. */
public final class VehicleVisualStateTest {
    private static int checks;
    private static void expect(int expected,int actual,String label){checks++;if(expected!=actual)throw new AssertionError(label+": expected "+expected+", got "+actual);}
    public static void main(String[] args){
        long first=VehicleData.beginCan();VehicleData.canProfile(first,852241);
        for(int i=1;i<=5;i++){
            expect(-1,VehicleData.doorState(i,"auto"),"missing state "+i);
            VehicleData.canDoor(first,i,1);expect(1,VehicleData.doorState(i,"can"),"open state "+i);
            VehicleData.canDoor(first,i,0);expect(0,VehicleData.doorState(i,"auto"),"closed state "+i);
        }
        VehicleData.canDoor(first,0,1);expect(-1,VehicleData.doorState(0,"can"),"capo not confirmed");
        expect(-1,VehicleData.doorState(1,"off"),"disabled source");
        expect(-1,VehicleData.doorState(1,"obd"),"ELM327 does not provide doors");
        expect(-1,VehicleData.doorState(-1,"auto"),"negative index");expect(-1,VehicleData.doorState(6,"auto"),"out of range");
        VehicleData.canDoor(first,1,7);expect(-1,VehicleData.doorState(1,"auto"),"invalid scalar");
        long next=VehicleData.beginCan();VehicleData.canProfile(next,1048849);VehicleData.canDoor(next,1,1);
        VehicleData.canDoor(first,1,0);expect(1,VehicleData.doorState(1,"auto"),"old callback cannot alter new session");
        VehicleData.canProfile(first,1049024);expect(1048849,VehicleData.canProfile,"old profile cannot overwrite new");
        VehicleData.endCan(first);expect(1,VehicleData.doorState(1,"auto"),"old disconnect cannot clear new state");
        VehicleData.endCan(next);for(int i=0;i<6;i++)expect(-1,VehicleData.doorState(i,"auto"),"disconnect clears state "+i);
        expect(0,VehicleData.canProfile,"disconnect clears active profile");
        long current=VehicleData.beginCan();VehicleData.canProfile(current,852241);VehicleData.STORE.setOnline(TelemetryStore.Source.CAN,true,current);
        VehicleData.STORE.put(TelemetryStore.Source.CAN,Metric.TIRE_TEMP_FL,25,current);
        if(!VehicleData.readout(Metric.TIRE_TEMP_FL,"auto").detail().startsWith("CAN"))throw new AssertionError("Temperature source must be CAN");checks++;
        if(!VehicleData.readout(Metric.RPM,"auto").detail().contains("ELM327"))throw new AssertionError("Engine source must be ELM327");checks++;
        VehicleData.endCan(current);
        System.out.println("PASS "+checks+" TX8 visual-state and stale-session checks (isolated fixture; no vehicle).");
    }
}
