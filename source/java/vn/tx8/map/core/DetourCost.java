package vn.tx8.map.core;

import java.util.Locale;

/** Compares identical ordered journeys, with a POI inserted immediately after the origin. */
public final class DetourCost {
    public final RouteCost direct,via;
    public final double extraMeters,extraSeconds;
    public DetourCost(RouteCost direct,RouteCost via){
        if(direct==null||via==null||via.snapped.size()!=direct.snapped.size()+1)throw new IllegalArgumentException("Hai phương án không cùng hành trình");
        if(!direct.dataVersion.isEmpty()&&!via.dataVersion.isEmpty()&&!direct.dataVersion.equals(via.dataVersion))throw new IllegalArgumentException("Dữ liệu tuyến đã đổi. So sánh lại.");
        for(int i=0;i<direct.snapped.size();i++)if(NavPoint.distance(direct.snapped.get(i),via.snapped.get(i==0?0:i+1))>30)
            throw new IllegalArgumentException("Điểm ghép đường khác nhau. Chưa so sánh được.");
        this.direct=direct;this.via=via;extraMeters=via.meters-direct.meters;extraSeconds=via.seconds-direct.seconds;
    }
    public String summary(){return distance(extraMeters)+" · "+duration(extraSeconds)+" lái";}
    public static String totalDuration(double seconds){
        if(!Double.isFinite(seconds)||seconds<0)throw new IllegalArgumentException();if(seconds<1)return "~0 phút";if(seconds<60)return "<1 phút";
        long minutes=Math.max(1,Math.round(seconds/60));return minutes<60?minutes+" phút":minutes/60+" giờ "+minutes%60+" phút";
    }
    public static String distance(double meters){
        if(!Double.isFinite(meters))throw new IllegalArgumentException();double abs=Math.abs(meters);if(abs<1)return "~0 m";
        return (meters<0?"−":"+")+(abs<1000?Math.max(10,Math.round(abs/10)*10)+" m":String.format(new Locale("vi","VN"),"%.1f km",abs/1000));
    }
    public static String duration(double seconds){
        if(!Double.isFinite(seconds))throw new IllegalArgumentException();double abs=Math.abs(seconds);if(abs<1)return "~0 phút";
        String sign=seconds<0?"−":"+";if(abs<60)return sign+"<1 phút";
        long minutes=Math.max(1,Math.round(abs/60));return sign+(minutes<60?minutes+" phút":minutes/60+" giờ "+minutes%60+" phút");
    }
}
