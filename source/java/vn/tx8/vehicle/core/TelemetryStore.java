package vn.tx8.vehicle.core;

import java.util.EnumMap;
import java.util.function.LongSupplier;

/** Per-source readings; never persists measurements or substitutes zero for absent data. */
public final class TelemetryStore {
    public enum Source {CAN, OBD}
    public enum Availability {READY, DISABLED, OFFLINE, WAITING, EXPIRED}
    public static final class Snapshot {
        public final Reading reading;public final Availability availability;
        public final boolean canOnline,obdOnline;public final long observedAt;
        private Snapshot(Reading reading,Availability availability,boolean canOnline,boolean obdOnline,long observedAt){this.reading=reading;this.availability=availability;this.canOnline=canOnline;this.obdOnline=obdOnline;this.observedAt=observedAt;}
    }
    public static final class Reading {
        public final double value;public final long time;public final Source source;
        Reading(double value,long time,Source source){this.value=value;this.time=time;this.source=source;}
    }
    private final LongSupplier clock;
    private final EnumMap<Source,EnumMap<Metric,Reading>> values=new EnumMap<>(Source.class);
    private final EnumMap<Source,Boolean> online=new EnumMap<>(Source.class);
    private final EnumMap<Source,Long> sessions=new EnumMap<>(Source.class);
    public TelemetryStore(LongSupplier clock){this.clock=clock;for(Source s:Source.values()){values.put(s,new EnumMap<>(Metric.class));online.put(s,false);sessions.put(s,0L);}}
    public synchronized long begin(Source source){long token=sessions.get(source)+1;sessions.put(source,token);setOnline(source,false);return token;}
    public synchronized boolean owns(Source source,long token){return sessions.get(source)==token;}
    public synchronized void end(Source source,long token){if(owns(source,token)){setOnline(source,false);sessions.put(source,token+1);}}
    public synchronized void setOnline(Source source,boolean value,long token){if(owns(source,token))setOnline(source,value);}
    public synchronized boolean put(Source source,Metric metric,double value,long token){return owns(source,token)&&put(source,metric,value);}
    public synchronized void invalidate(Source source,Metric metric,long token){if(owns(source,token))invalidate(source,metric);}
    public synchronized void setOnline(Source source,boolean value){online.put(source,value);if(!value)values.get(source).clear();}
    public synchronized boolean put(Source source,Metric metric,double value){return putAt(source,metric,value,clock.getAsLong());}
    public synchronized boolean putAt(Source source,Metric metric,double value,long time,long token){return owns(source,token)&&putAt(source,metric,value,time);} public synchronized boolean putAt(Source source,Metric metric,double value,long time){if(!metric.accepts(value)||time<0||time>clock.getAsLong())return false;values.get(source).put(metric,new Reading(value,time,source));return true;}
    public synchronized void invalidate(Source source,Metric metric){values.get(source).remove(metric);}
    private boolean fresh(Reading r,Metric m,long now){return r!=null&&online.get(r.source)&&now>=r.time&&now-r.time<=m.ttl;}
    private Reading select(Metric metric,String mode,long now){if("off".equals(mode))return null;Reading can=values.get(Source.CAN).get(metric),obd=values.get(Source.OBD).get(metric);if(!"obd".equals(mode)&&fresh(can,metric,now))return can;if(!"can".equals(mode)&&fresh(obd,metric,now))return obd;return null;}
    public synchronized Reading get(Metric metric,String mode){return select(metric,mode,clock.getAsLong());}
    public synchronized Snapshot inspect(Metric metric,String mode){
        long now=clock.getAsLong();boolean canOnline=online.get(Source.CAN),obdOnline=online.get(Source.OBD);Reading reading=select(metric,mode,now);Availability state;
        if("off".equals(mode))state=Availability.DISABLED;
        else if(reading!=null)state=Availability.READY;
        else {
            boolean canAllowed=!"obd".equals(mode)&&canOnline,obdAllowed=!"can".equals(mode)&&obdOnline;
            if(!canAllowed&&!obdAllowed)state=Availability.OFFLINE;
            else if((canAllowed&&values.get(Source.CAN).get(metric)!=null)||(obdAllowed&&values.get(Source.OBD).get(metric)!=null))state=Availability.EXPIRED;
            else state=Availability.WAITING;
        }
        return new Snapshot(reading,state,canOnline,obdOnline,now);
    }
    public long now(){return clock.getAsLong();}
}
