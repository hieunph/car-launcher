package vn.tx8.vehicle.core;

import java.util.EnumSet;
import java.util.Set;

public final class VehicleReadoutTest {
    private static int checks;
    private static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    private static MetricReadout read(TelemetryStore store,Metric metric,String mode,boolean can,Set<Metric> pids){return MetricReadout.of(metric,mode,store.inspect(metric,mode),can,pids);}
    public static void main(String[] args){
        final long[] now={100};TelemetryStore store=new TelemetryStore(()->now[0]);
        Set<Metric> none=EnumSet.noneOf(Metric.class),pids=EnumSet.of(Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL);
        check(store.inspect(Metric.RPM,"auto").availability==TelemetryStore.Availability.OFFLINE,"offline distinguished from no sample");
        check(read(store,Metric.RPM,"auto",false,pids).state==MetricReadout.State.WAITING_OBD,"engine requires ELM until CAN mapped");
        check(read(store,Metric.RPM,"can",false,pids).state==MetricReadout.State.CAN_UNMAPPED,"CAN-only cannot imply unsupported engine mapping");
        check(read(store,Metric.TIRE_FL,"obd",true,pids).state==MetricReadout.State.OBD_UNSUPPORTED,"standard ELM has no TPMS");
        check(read(store,Metric.TIRE_FL,"auto",true,pids).state==MetricReadout.State.WAITING_CAN,"TPMS waits for compatible CAN");
        long obd=store.begin(TelemetryStore.Source.OBD);store.setOnline(TelemetryStore.Source.OBD,true,obd);
        check(store.inspect(Metric.RPM,"obd").availability==TelemetryStore.Availability.WAITING,"connected is not a measurement");
        check(read(store,Metric.RPM,"auto",false,pids).state==MetricReadout.State.WAITING_VALUE,"supported PID waits for response");
        check(read(store,Metric.RPM,"obd",false,none).state==MetricReadout.State.OBD_UNSUPPORTED,"missing advertised PID explained");
        check(read(store,Metric.ADAPTER_VOLTAGE,"obd",false,none).state==MetricReadout.State.WAITING_VALUE,"ATRV is not an advertised Mode01 PID");
        store.put(TelemetryStore.Source.OBD,Metric.RPM,0,obd);MetricReadout stopped=read(store,Metric.RPM,"auto",false,pids);
        check(stopped.state==MetricReadout.State.READY&&stopped.number(false).equals("0"),"real zero RPM retained");
        check(stopped.snapshot.reading==store.get(Metric.RPM,"auto"),"snapshot and existing selection agree");
        check(stopped.compact().contains("ELM327"),"actual selected source exposed");
        check(read(store,Metric.RPM,"off",false,pids).state==MetricReadout.State.DISABLED,"off takes precedence over valid values");
        check(read(store,Metric.RPM,"off",false,pids).value().equals("—"),"disabled values hidden");
        now[0]=4101;MetricReadout expired=read(store,Metric.RPM,"auto",false,pids);
        check(expired.state==MetricReadout.State.EXPIRED&&expired.value().equals("—"),"TTL expiry does not become zero or live data");
        store.setOnline(TelemetryStore.Source.OBD,false,obd);
        check(read(store,Metric.RPM,"auto",false,pids).state==MetricReadout.State.WAITING_OBD,"disconnect clears old values immediately");
        now[0]=5000;long can=store.begin(TelemetryStore.Source.CAN);store.setOnline(TelemetryStore.Source.CAN,true,can);store.put(TelemetryStore.Source.CAN,Metric.RPM,800,can);
        obd=store.begin(TelemetryStore.Source.OBD);store.setOnline(TelemetryStore.Source.OBD,true,obd);now[0]=8000;store.put(TelemetryStore.Source.OBD,Metric.RPM,820,obd);
        check(read(store,Metric.RPM,"auto",true,pids).snapshot.reading.source==TelemetryStore.Source.CAN,"verified CAN wins while fresh");
        now[0]=9001;MetricReadout fallback=read(store,Metric.RPM,"auto",true,pids);
        check(fallback.state==MetricReadout.State.READY&&fallback.snapshot.reading.source==TelemetryStore.Source.OBD,"fresh OBD replaces expired CAN");
        check(read(store,Metric.RPM,"can",true,pids).state==MetricReadout.State.EXPIRED,"CAN-only cannot show OBD fallback");
        now[0]=7000;check(read(store,Metric.RPM,"obd",true,pids).value().equals("—"),"clock rollback hides future observations");
        now[0]=10000;store.put(TelemetryStore.Source.OBD,Metric.ADAPTER_VOLTAGE,12.6,obd);
        check(read(store,Metric.VOLTAGE,"obd",false,pids).value().equals("—"),"adapter voltage never substitutes ECU voltage");
        store.put(TelemetryStore.Source.OBD,Metric.VOLTAGE,13.456,obd);MetricReadout voltage=read(store,Metric.VOLTAGE,"obd",false,pids);
        check(voltage.number(false).equals("13.5")&&voltage.value().equals("13.46 V"),"summary and detail precision");
        store.put(TelemetryStore.Source.OBD,Metric.COOLANT,-40,obd);check(read(store,Metric.COOLANT,"obd",false,pids).number(false).equals("-40"),"negative coolant is valid");
        store.put(TelemetryStore.Source.OBD,Metric.FUEL,100,obd);check(read(store,Metric.FUEL,"obd",false,pids).value().equals("100 %"),"fuel percentage unit");
        check(MgHsCanProfile.supports(Metric.TIRE_FL)&&!MgHsCanProfile.supports(Metric.RPM)&&!MgHsCanProfile.supports(Metric.VOLTAGE),"capabilities reflect implemented MG HS decoder");
        System.out.println("PASS "+checks+" readout, capability, missing-state and precision checks (fixtures).");
    }
}
