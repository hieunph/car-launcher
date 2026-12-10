package vn.tx8.vehicle.tests;

import vn.tx8.vehicle.VehicleData;

/** Runs in an isolated app_process; never modifies the launcher's live vehicle state. */
public final class VehicleVisualStateTest {
    private static int checks;
    private static void expect(int expected,int actual,String label){checks++;if(expected!=actual)throw new AssertionError(label+": expected "+expected+", got "+actual);}
    public static void main(String[] args){
        VehicleData.clearCan();
        for(int i=0;i<6;i++){
            expect(-1,VehicleData.doorState(i,"auto"),"missing state "+i);
            VehicleData.door(i,1);expect(1,VehicleData.doorState(i,"can"),"open state "+i);
            VehicleData.door(i,0);expect(0,VehicleData.doorState(i,"auto"),"closed state "+i);
        }
        expect(-1,VehicleData.doorState(0,"off"),"disabled source");
        expect(-1,VehicleData.doorState(0,"obd"),"OBD does not provide door state");
        expect(-1,VehicleData.doorState(-1,"auto"),"negative index");
        expect(-1,VehicleData.doorState(6,"auto"),"out of range index");
        VehicleData.door(0,7);expect(-1,VehicleData.doorState(0,"auto"),"invalid CAN value");
        VehicleData.clearCan();for(int i=0;i<6;i++)expect(-1,VehicleData.doorState(i,"auto"),"disconnect clears state "+i);
        System.out.println("PASS "+checks+" vehicle visual-state checks (isolated fixture; no physical car).");
    }
}
