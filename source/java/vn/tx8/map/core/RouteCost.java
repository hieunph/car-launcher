package vn.tx8.map.core;

import java.util.*;

/** Road-routing totals for ordered stops. No straight-line speed fallback. */
public final class RouteCost {
    public final List<NavPoint> snapped;
    public final double meters,seconds;
    public final String dataVersion;
    public RouteCost(List<NavPoint> snapped,double meters,double seconds,String version){
        if(snapped==null||snapped.size()<2||snapped.size()>8||!valid(meters)||!valid(seconds)||meters>100000000||seconds>31536000||(meters>1&&seconds==0))
            throw new IllegalArgumentException("Số liệu tuyến không hợp lệ");
        for(NavPoint p:snapped)if(p==null)throw new IllegalArgumentException("Thiếu điểm ghép đường");
        this.snapped=Collections.unmodifiableList(new ArrayList<>(snapped));this.meters=meters;this.seconds=seconds;dataVersion=version==null?"":version;
    }
    private static boolean valid(double value){return Double.isFinite(value)&&value>=0;}
}
