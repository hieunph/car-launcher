package vn.tx8.vehicle.core;

/** Regression fixtures for the APK-confirmed TX8 profile and source boundary. */
public final class Tx8ProtocolTest {
    private static int checks;
    private static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
    private static double value(TelemetryStore store,Metric metric){TelemetryStore.Reading r=store.get(metric,"auto");if(r==null)throw new AssertionError("Missing "+metric);return r.value;}
    public static void main(String[] args){
        long[] now={100};TelemetryStore store=new TelemetryStore(()->now[0]);long token=store.begin(TelemetryStore.Source.CAN);
        int[] doors={-1,-1,-1,-1,-1,-1},profiles={0};
        MgHsCanReader.Listener listener=new MgHsCanReader.Listener(){public void profile(int id){profiles[0]=id;java.util.Arrays.fill(doors,-1);}public void door(int index,int state){doors[index]=state;}};
        MgHsCanReader reader=new MgHsCanReader(store,token,listener);
        check(!reader.accept(160,23,now[0]),"no values before profile");
        check(reader.accept(1000,1049024,now[0])&&profiles[0]==1049024,"unsupported profile recorded without fallback");
        check(!reader.accept(160,23,now[0]),"6606 profile never decoded as RZC");
        check(!reader.accept(168,1,now[0])&&!reader.accept(27,22,now[0]),"new signals require a supported profile");
        check(reader.accept(1000,852241,now[0]),"verified 2019 RZC profile");
        check(!reader.accept(0,1,now[0])&&doors[0]==-1,"capo not claimed from incomplete decoder evidence");
        for(int i=0;i<4;i++){
            int code=MgHsCanProfile.FIRST_TIRE_ALARM+i;
            Metric alarm=MgHsCanProfile.TIRE_ALARMS[i];
            check(reader.accept(code,0,now[0])&&store.get(alarm,"auto")==null,"reset zero does not report a tire state "+i);
            check(reader.accept(code,1,now[0])&&value(store,alarm)==1,"active warning in wheel order "+i);
            check(store.get(alarm,"obd")==null,"tire warning requires CAN "+i);
            check(reader.accept(code,2,now[0])&&store.get(alarm,"auto")==null,"undocumented warning clears previous state "+i);
            reader.accept(code,1,now[0]);
            check(reader.accept(code,0,now[0])&&store.get(alarm,"auto")==null,"zero clears active warning "+i);
        }
        check(reader.accept(11,0,now[0])&&reader.accept(21,0,now[0]),"session can buffer stock climate snapshots");
        check(store.get(Metric.HVAC_AC,"auto")==null&&store.get(Metric.HVAC_FAN,"auto")==null,"zero CAN defaults need a valid climate setpoint");
        check(reader.accept(27,0,now[0])&&store.get(Metric.HVAC_LEFT,"auto")==null,"reset zero does not show as climate setpoint");
        check(reader.accept(27,21,now[0])&&value(store,Metric.HVAC_LEFT)==21,"left climate setpoint in Celsius");
        check(reader.accept(28,26,now[0])&&value(store,Metric.HVAC_RIGHT)==26,"right climate setpoint in Celsius");
        check(value(store,Metric.HVAC_AC)==0&&value(store,Metric.HVAC_FAN)==0,"confirmed climate supports A/C off and fan zero");
        check(!ClimateAction.FAN_DOWN.canAdjust(store.get(Metric.HVAC_FAN,"can")),"fan down disabled at zero");
        check(reader.accept(21,15,now[0])&&value(store,Metric.HVAC_FAN)==15,"fan auto code");
        check(reader.accept(11,1,now[0])&&value(store,Metric.HVAC_AC)==1,"AC on scalar");
        check(reader.accept(11,2,now[0])&&store.get(Metric.HVAC_AC,"auto")==null,"invalid AC state cleared");
        check(!ClimateAction.TOGGLE_AC.canAdjust(store.get(Metric.HVAC_AC,"can")),"unknown AC cannot toggle");
        reader.accept(27,-2,now[0]);reader.accept(28,-3,now[0]);
        check("LO".equals(MetricReadout.of(Metric.HVAC_LEFT,"auto",store.inspect(Metric.HVAC_LEFT,"auto"),true,java.util.Collections.emptySet()).value()),"stock LOW rendered as LO");
        check("HI".equals(MetricReadout.of(Metric.HVAC_RIGHT,"auto",store.inspect(Metric.HVAC_RIGHT,"auto"),true,java.util.Collections.emptySet()).value()),"stock HI rendered as HI");
        check(reader.accept(28,37,now[0])&&store.get(Metric.HVAC_RIGHT,"auto")==null,"undocumented setpoint clears previous value");
        reader.accept(169,1,now[0]);
        check(!reader.accept(500,1,now[0]),"other vehicle codes rejected");
        for(int i=1;i<=5;i++){reader.accept(i,1,now[0]);check(doors[i]==1,"door open "+i);reader.accept(i,0,now[0]);check(doors[i]==0,"door closed "+i);reader.accept(i,2,now[0]);check(doors[i]==-1,"invalid door unknown "+i);}
        reader.accept(160,23,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"pressure waits for explicit unit");
        reader.accept(172,0,now[0]);check(value(store,Metric.TIRE_FL)==230,"buffered kPa pressure");
        for(int i=0;i<4;i++){reader.accept(160+i,24+i,now[0]);check(value(store,MgHsCanProfile.PRESSURES[i])==240+i*10,"wheel pressure order "+i);reader.accept(164+i,80+i,now[0]);check(value(store,MgHsCanProfile.TEMPERATURES[i])==20+i,"wheel temperature order "+i);}
        reader.accept(164,255,now[0]);check(store.get(Metric.TIRE_TEMP_FL,"auto")==null,"255 temperature unavailable");
        reader.accept(164,0,now[0]);check(value(store,Metric.TIRE_TEMP_FL)==-60,"valid temperature zero byte is not missing");
        reader.accept(160,255,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"255 pressure unavailable");
        reader.accept(160,0,now[0]);check(value(store,Metric.TIRE_FL)==0,"reported flat tire pressure not hidden");
        reader.accept(172,1,now[0]);for(Metric pressure:MgHsCanProfile.PRESSURES)check(store.get(pressure,"auto")==null,"unit transition invalidates old raw value "+pressure);
        reader.accept(160,23,now[0]);check(value(store,Metric.TIRE_FL)==230,"bar tenths normalized to kPa");
        reader.accept(172,2,now[0]);reader.accept(160,35,now[0]);check(Math.abs(value(store,Metric.TIRE_FL)-241.316505255)<.0001,"psi normalized once");
        reader.accept(172,9,now[0]);reader.accept(172,0,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"bad unit discards cached pressure");
        reader.accept(160,23,now[0]);now[0]=120101;reader.accept(172,0,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"unit callback never refreshes old measurement time");
        check(store.get(Metric.TIRE_ALARM_FR,"auto")==null,"tire alarms expire");
        check(value(store,Metric.HVAC_LEFT)==-2&&value(store,Metric.HVAC_FAN)==15,"confirmed HVAC values persist when MainServer has no changes");
        check(!ClimateAction.LEFT_DOWN.canAdjust(store.get(Metric.HVAC_LEFT,"can")),"LO cannot be lowered");
        reader.accept(28,20,now[0]);reader.accept(168,1,now[0]);
        reader.accept(1000,1048849,now[0]);
        check(store.get(Metric.HVAC_RIGHT,"auto")==null&&store.get(Metric.TIRE_ALARM_FL,"auto")==null
            &&store.get(Metric.HVAC_FAN,"auto")==null,"changing profile clears climate and alarms");
        check(reader.accept(168,1,now[0])&&reader.accept(27,16,now[0])&&value(store,Metric.HVAC_LEFT)==16,"HIGH profile accepts verified updates");
        for(Metric metric:MgHsCanProfile.TEMPERATURES)check(store.get(metric,"auto")==null,"profile transition clears tire temperatures "+metric);
        reader.accept(160,24,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"new profile has no inherited pressure unit");
        reader.accept(172,0,now[0]);check(value(store,Metric.TIRE_FL)==240,"HIGH RZC reads with own unit");
        reader.accept(1000,2228497,now[0]);check(store.get(Metric.TIRE_FL,"auto")==null,"HS2023 not silently mapped to HS2019");
        long next=store.begin(TelemetryStore.Source.CAN);check(!reader.accept(1000,852241,now[0]),"old reader cannot re-enable replaced session");
        check(!store.putAt(TelemetryStore.Source.CAN,Metric.TIRE_FL,230,now[0],token),"timestamped old session write rejected");
        check(store.owns(TelemetryStore.Source.CAN,next),"new owner unchanged");
        check(ElmProtocol.isHomePid(0x0C)&&ElmProtocol.isHomePid(0x05)&&ElmProtocol.isHomePid(0x42)&&ElmProtocol.isHomePid(0x2F),"four active Home PIDs");
        check(!ElmProtocol.isHomePid(0x0D)&&!ElmProtocol.isHomePid(0x04)&&!ElmProtocol.isHomePid(0x0F)&&!ElmProtocol.isHomePid(0x11),"unused speed load intake throttle not polled");
        for(Metric metric:new Metric[]{Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL})check(!MgHsCanProfile.supports(metric)&&ElmProtocol.pidLabel(metric).startsWith("PID 01"),"engine source explicitly ELM327 "+metric);
        System.out.println("PASS "+checks+" TX8 profile, scalar decoding, units, ownership and source checks (APK-derived fixtures; no live vehicle).");
    }
}
