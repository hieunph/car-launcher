package vn.tx8.vehicle.core;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline protocol fixtures. These are not physical-car/Bluetooth acceptance tests. */
public final class VehicleCoreTest {
    static int count;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);count++;}
    static void near(Double actual,double expected,String name){check(actual!=null&&Math.abs(actual-expected)<.001,name);}
    static final class FakePort implements ElmSession.Port {
        final ArrayDeque<Integer> queue=new ArrayDeque<>();final List<String> commands=new ArrayList<>();final Map<String,String> responses=new HashMap<>();final StringBuilder pending=new StringBuilder();boolean closed;
        final InputStream in=new InputStream(){public int available(){return queue.size();}public int read(){return queue.isEmpty()?-1:queue.removeFirst();}};
        final OutputStream out=new OutputStream(){public void write(int b){if(b==13){String command=pending.toString();pending.setLength(0);commands.add(command);String response=responses.getOrDefault(command,"OK\r>");for(byte value:response.getBytes(StandardCharsets.US_ASCII))queue.add(value&255);}else pending.append((char)b);}};
        public InputStream input(){return in;}public OutputStream output(){return out;}public void close(){closed=true;}
    }
    public static void main(String[] args)throws Exception{
        near(ElmProtocol.decode("010C\r41 0C 1A F8\r>",0x0C),1726,"RPM formula / echoed request");
        near(ElmProtocol.decode("SEARCHING...\r7E8 04 41 0C 1A F8\r>",0x0C),1726,"CAN header and search line");
        near(ElmProtocol.decode("18DAF11004410C1AF8\r>",0x0C),1726,"29-bit CAN header");
        near(ElmProtocol.decode("410D3C",0x0D),60,"speed km/h");near(ElmProtocol.decode("41057B",5),83,"coolant degrees C");
        near(ElmProtocol.decode("414236B0",0x42),14,"module voltage /1000");near(ElmProtocol.decode("412FFF",0x2F),100,"fuel percentage maximum");
        near(ElmProtocol.decode("410500",5),-40,"coolant negative bound");
        check(ElmProtocol.decode("NO DATA",0x0C)==null,"NO DATA is absent, never zero");
        check(ElmProtocol.decode("410C1A",0x0C)==null,"truncated frame rejected");
        check(ElmProtocol.decode("410D3C",0x0C)==null,"different PID cannot fill RPM");
        check(ElmProtocol.decode("CAN ERROR\rUNABLE TO CONNECT",0x0D)==null,"errors rejected");
        near(ElmProtocol.adapterVoltage("ATRV\r12.6V\r>"),12.6,"adapter voltage separate source metric");
        check(ElmProtocol.adapterVoltage("ELM327 v1.5")==null,"adapter identity is not voltage");
        FakePort port=new FakePort();port.responses.put("ATI","ELM327 v2.1\r>");port.responses.put("ATAT1","?\r>");port.responses.put("0100","410008180001\r>");port.responses.put("0120","412000020001\r>");port.responses.put("0140","414040000000\r>");
        Set<Integer> pids=new ElmSession(port,100).initialize();check(pids.equals(new HashSet<>(Arrays.asList(5,12,13,47,66))),"capability pages 00/20/40, no blind polling");
        check(port.commands.contains("0140"),"follow capability continuation bit");
        int before=port.commands.size();try{new ElmSession(port,100).command("04");throw new AssertionError("clear-fault request accepted");}catch(IllegalArgumentException expected){check(port.commands.size()==before,"fault-clearing blocked before IO");}
        try{new ElmSession(port,100).command("ATSH7E0");throw new AssertionError("arbitrary adapter command accepted");}catch(IllegalArgumentException expected){count++;}
        FakePort timeout=new FakePort();timeout.responses.put("010D","410D3C");try{new ElmSession(timeout,30).command("010D");throw new AssertionError("missing prompt accepted");}catch(InterruptedIOException expected){count++;}
        FakePort overflow=new FakePort();overflow.responses.put("010D",String.join("",Collections.nCopies(8200,"A"))+">");try{new ElmSession(overflow,100).command("010D");throw new AssertionError("overflow accepted");}catch(IOException expected){count++;}
        FakePort interrupted=new FakePort();Thread.currentThread().interrupt();try{new ElmSession(interrupted,100).command("010D");throw new AssertionError("cancel ignored");}catch(InterruptedException expected){check(interrupted.commands.isEmpty(),"cancelled read sends nothing");}finally{Thread.interrupted();}
        check(MgHsCanProfile.matches(852241)&&MgHsCanProfile.matches(1048849)&&!MgHsCanProfile.matches(273),"exact MG HS profile IDs only");
        near(MgHsCanProfile.tireKpa(23,0),230,"CAN kPa scale");near(MgHsCanProfile.tireKpa(23,1),230,"CAN bar scale");near(MgHsCanProfile.tireKpa(35,2),241.316505255,"CAN psi conversion");
        check(MgHsCanProfile.tireKpa(255,0)==null&&MgHsCanProfile.tireKpa(65535,1)==null,"CAN unavailable sentinels");check(MgHsCanProfile.tireKpa(0,0)==0.0&&MgHsCanProfile.tireKpa(23,3)==null,"reported zero pressure retained / unknown unit hidden");
        long[] time={100};TelemetryStore store=new TelemetryStore(()->time[0]);long can=store.begin(TelemetryStore.Source.CAN),obd=store.begin(TelemetryStore.Source.OBD);store.setOnline(TelemetryStore.Source.CAN,true,can);store.setOnline(TelemetryStore.Source.OBD,true,obd);store.put(TelemetryStore.Source.CAN,Metric.SPEED,40,can);time[0]=3000;store.put(TelemetryStore.Source.OBD,Metric.SPEED,41,obd);
        check(store.get(Metric.SPEED,"auto").source==TelemetryStore.Source.CAN,"auto prefers fresh CAN");time[0]=4200;check(store.get(Metric.SPEED,"auto").source==TelemetryStore.Source.OBD,"stale CAN falls back to fresh OBD");check(store.get(Metric.SPEED,"can")==null,"CAN-only cannot silently use OBD");check(store.get(Metric.SPEED,"off")==null,"off mode hides readings");
        store.setOnline(TelemetryStore.Source.OBD,false,obd);check(store.get(Metric.SPEED,"auto")==null,"disconnect clears readings immediately");
        long next=store.begin(TelemetryStore.Source.OBD);store.setOnline(TelemetryStore.Source.OBD,true,next);check(!store.put(TelemetryStore.Source.OBD,Metric.SPEED,99,obd),"previous connection cannot write into new session");store.put(TelemetryStore.Source.OBD,Metric.SPEED,42,next);store.end(TelemetryStore.Source.OBD,obd);check(store.get(Metric.SPEED,"auto").value==42,"old connection cleanup cannot clear new readings");
        check(!store.put(TelemetryStore.Source.OBD,Metric.SPEED,Double.NaN,next)&&!store.put(TelemetryStore.Source.OBD,Metric.RPM,100000,next),"invalid values rejected");
        check(!store.putAt(TelemetryStore.Source.CAN,Metric.TIRE_FL,230,time[0]+1),"future timestamp rejected");
        System.out.println("PASS "+count+" protocol, freshness, fallback and cancellation checks (fixtures; no physical car).");
    }
}
