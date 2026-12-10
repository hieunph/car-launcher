package vn.tx8.wyn;

import java.util.function.LongSupplier;

/** Short-lived, in-memory snapshots. Disconnects and old reader sessions cannot leave stale signs. */
public final class WynStore {
    public static final long MAX_AGE_MS=5000;
    private final LongSupplier clock;
    private WynReading reading;
    private long session;
    public WynStore(LongSupplier clock){this.clock=clock;}
    public synchronized long begin(){reading=null;return ++session;}
    public synchronized void accept(long token,WynReading value){if(token!=session)return;long now=clock.getAsLong();reading=value!=null&&value.observedAt<=now&&now-value.observedAt<=MAX_AGE_MS?value:null;}
    public synchronized void clear(long token){if(token==session)reading=null;}
    public synchronized void clear(){reading=null;}
    public synchronized void end(long token){if(token==session){reading=null;session++;}}
    public synchronized WynReading get(){long now=clock.getAsLong();if(reading!=null&&(now<reading.observedAt||now-reading.observedAt>MAX_AGE_MS))reading=null;return reading;}
}
