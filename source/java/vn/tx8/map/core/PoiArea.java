package vn.tx8.map.core;

import java.util.*;

/** Bounded geometry for an explicit POI search; distances are geometric, never driving detours. */
public final class PoiArea {
    public static final double HORIZON=30000,CORRIDOR=800,DESTINATION_RADIUS=2000;
    public final RoutePlan route;
    public final NavPoint destination;
    public final double start,end;
    public final boolean alongRoute;
    public final List<NavPoint> queryPoints;
    private PoiArea(RoutePlan route,NavPoint destination,double start,double end,boolean along,List<NavPoint> points){
        this.route=route;this.destination=destination;this.start=start;this.end=end;alongRoute=along;
        queryPoints=Collections.unmodifiableList(new ArrayList<>(points));
    }
    public static PoiArea near(NavPoint destination){
        if(destination==null)throw new IllegalArgumentException("Chọn điểm đến trước khi tìm tiện ích");
        return new PoiArea(null,destination,0,0,false,Collections.singletonList(destination));
    }
    public static PoiArea along(RoutePlan route,double fromGeometryMeters){
        if(route==null||!Double.isFinite(fromGeometryMeters))throw new IllegalArgumentException("Tính tuyến trước khi tìm tiện ích dọc tuyến");
        double start=Math.max(0,Math.min(route.geometryMeters,fromGeometryMeters)),end=Math.min(route.geometryMeters,start+HORIZON);
        List<NavPoint> sampled=new ArrayList<>();
        // At most 500m of route between samples. The query's 1100m buffer covers
        // the true 800m corridor even where a sampled chord cuts a tight bend.
        for(double at=start;at<end;at+=500)sampled.add(at(route,at));
        sampled.add(at(route,end));
        return new PoiArea(route,route.points.get(route.points.size()-1),start,end,true,sampled);
    }
    public String label(){return alongRoute?"Dọc chặng · "+String.format(new Locale("vi","VN"),"%.1f km",(end-start)/1000)+" phía trước · cách tuyến ≤800m":"Gần đích cuối · bán kính 2km";}
    public Hit hit(NavPoint point){
        if(!alongRoute){double d=NavPoint.distance(point,destination);return d<=DESTINATION_RADIUS?new Hit(d,d):null;}
        double best=Double.POSITIVE_INFINITY,along=0;
        double scale=Math.max(.000001,Math.cos(Math.toRadians(point.latitude)));
        for(int i=0;i<route.points.size()-1;i++){
            NavPoint a=route.points.get(i),b=route.points.get(i+1);
            double ax=delta(a.longitude-point.longitude)*scale*111195,ay=(a.latitude-point.latitude)*111195;
            double bx=delta(b.longitude-point.longitude)*scale*111195,by=(b.latitude-point.latitude)*111195;
            double dx=bx-ax,dy=by-ay,length=dx*dx+dy*dy;
            double t=length<.000001?0:Math.max(0,Math.min(1,-(ax*dx+ay*dy)/length));
            double distance=Math.hypot(ax+t*dx,ay+t*dy),at=route.cumulative[i]+t*(route.cumulative[i+1]-route.cumulative[i]);
            boolean inWindow=at>=start-30&&at<=end;
            if(distance<best-.5||(Math.abs(distance-best)<=.5&&inWindow&&(along<start-30||along>end))){best=distance;along=at;}
        }
        if(best>CORRIDOR||along<start-30||along>end)return null;
        return new Hit(best,Math.max(0,along-start));
    }
    public String query(String category){
        if(!category.equals("all")&&!category.equals("fuel")&&!category.equals("parking"))throw new IllegalArgumentException("Loại tiện ích không hợp lệ");
        StringBuilder text=new StringBuilder("[out:json][timeout:20][maxsize:33554432];nwr[\"amenity\"~\"^(");
        text.append(category.equals("all")?"fuel|parking":category).append(")$\"](around:").append(alongRoute?1100:2000);
        for(NavPoint p:queryPoints)text.append(String.format(Locale.US,",%.6f,%.6f",p.latitude,p.longitude));
        return text.append(");out center 301;out count;").toString();
    }
    private static NavPoint at(RoutePlan route,double meters){
        int i=Arrays.binarySearch(route.cumulative,meters);if(i>=0)return route.points.get(i);
        i=Math.max(0,Math.min(route.points.size()-2,-i-2));NavPoint a=route.points.get(i),b=route.points.get(i+1);
        double length=route.cumulative[i+1]-route.cumulative[i],t=length<=0?0:(meters-route.cumulative[i])/length;
        double lon=a.longitude+delta(b.longitude-a.longitude)*t;if(lon>180)lon-=360;if(lon< -180)lon+=360;
        return new NavPoint(a.latitude+(b.latitude-a.latitude)*t,lon,"","");
    }
    private static double delta(double value){return value>180?value-360:value< -180?value+360:value;}
    public static final class Hit {public final double distance,ahead;Hit(double distance,double ahead){this.distance=distance;this.ahead=ahead;}}
}
