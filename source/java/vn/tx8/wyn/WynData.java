package vn.tx8.wyn;

import android.os.SystemClock;

public final class WynData {
    public static final WynStore STORE=new WynStore(SystemClock::elapsedRealtime);
    public static volatile boolean readerConnected;
    public static volatile String readerStatus="Chưa bật kết nối WYN";
    private WynData(){}
}
