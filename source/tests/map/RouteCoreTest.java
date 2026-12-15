import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RoutePlan;
import vn.tx8.map.core.RouteProgress;

public final class RouteCoreTest {
    private static int checks;
    public static void main(String[] args){
        expect(NavPoint.parse("10.7769, 106.7009")!=null,"coordinate input");
        expect(NavPoint.parse("geo:10.7769,106.7009")!=null,"geo coordinate input");
        for(String invalid:new String[]{"abc","10,106,8","NaN,106","Infinity,0","91,0","0,181","1;2"})expect(NavPoint.parse(invalid)==null,"reject malformed coordinates");
        NavPoint a=p(10,106),b=p(10.001,106),c=p(10.001,106.001);
        double first=NavPoint.distance(a,b),last=NavPoint.distance(b,c),total=first+last;
        expect(first>110&&first<112,"geodesic distance in meters");
        expect(NavPoint.distance(a,a)==0,"zero distance");
        expect(NavPoint.distance(p(0,179.999),p(0,-179.999))<225,"dateline distance uses shortest arc");
        List<RoutePlan.Step> steps=Arrays.asList(step("depart","straight",0,a),step("turn","right",first,b),step("arrive","straight",total,c));
        RoutePlan plan=new RoutePlan(Arrays.asList(a,b,c),steps,total,120);
        expect(Math.abs(plan.geometryMeters-total)<.001,"geometry arc length");
        try{plan.points.add(a);throw new AssertionError("mutable route");}catch(UnsupportedOperationException good){checks++;}
        RouteProgress tracker=new RouteProgress(plan);RouteProgress.Reading atStart=tracker.update(a,5);
        expect(!atStart.offRoute&&!atStart.arrival,"start is on route but not arrived");
        expect(Math.abs(atStart.remainingMeters-total)<.01,"full remaining distance at start");
        expect(atStart.next.instruction().contains("Rẽ phải"),"next turn skips departure");
        expect(Math.abs(atStart.nextMeters-first)<.01,"distance to next turn");
        RouteProgress.Reading midway=tracker.update(p(10.0005,106),5);
        expect(midway.remainingMeters<total*.8&&midway.remainingMeters>total*.7,"progress derives from projection");
        expect(midway.remainingSeconds<120&&midway.remainingSeconds>60,"remaining duration derives from position");
        RouteProgress.Reading jitter=tracker.update(p(10.00045,106),5);
        expect(Math.abs(jitter.remainingMeters-midway.remainingMeters)<.01,"small backward GPS jitter cannot rewind progress");
        RouteProgress.Reading off=tracker.update(p(10.0005,106.003),5);
        expect(off.offRoute&&off.lateralMeters>200,"off route is detected geometrically");
        expect(Math.abs(off.remainingMeters-midway.remainingMeters)<.01,"off-route sample cannot advance progress");
        expect(!off.arrival,"off-route sample cannot arrive");
        RouteProgress.Reading rejoined=tracker.update(p(10.001,106.0005),5);
        expect(!rejoined.offRoute&&rejoined.remainingMeters<total*.3,"rejoin advances to matching segment");
        RouteProgress.Reading arrived=tracker.update(c,5);
        expect(arrived.arrival&&arrived.remainingMeters<1,"arrival requires reaching route endpoint");
        expect(tracker.update(a,5).offRoute,"traveling far backwards requires a new route");
        expect(!new RouteProgress(plan).update(c,45).arrival,"inaccurate location cannot confirm arrival");
        RoutePlan dateline=new RoutePlan(Arrays.asList(p(0,179.999),p(0,-179.999)),Arrays.asList(step("arrive","straight",222,p(0,-179.999))),222,20);
        expect(new RouteProgress(dateline).update(p(0,180),5).lateralMeters<1,"projection handles dateline");
        List<NavPoint> repeated=Arrays.asList(a,a,b,c);RoutePlan repeat=new RoutePlan(repeated,steps,total,120);
        expect(Double.isFinite(new RouteProgress(repeat).update(a,5).remainingMeters),"zero-length segments remain finite");
        for(double value:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY}){
            try{new RoutePlan(Arrays.asList(a,b),steps,value,120);throw new AssertionError("bad distance accepted");}catch(IllegalArgumentException good){checks++;}
            try{new RoutePlan(Arrays.asList(a,b),steps,first,value);throw new AssertionError("bad duration accepted");}catch(IllegalArgumentException good){checks++;}
        }
        for(String[] test:new String[][]{{"turn","left","Rẽ trái"},{"turn","uturn","Quay đầu"},{"turn","slight right","Chếch phải"},{"fork","left","Giữ nhánh"},{"merge","right","Nhập làn"},{"off ramp","right","Ra khỏi"},{"arrive","left","Đến điểm đích"},{"depart","straight","Bắt đầu"},{"roundabout","right","lối 3"}}){
            RoutePlan.Step s=new RoutePlan.Step(test[0],test[1],"Nguyễn Huệ",3,0,a);expect(s.instruction().contains(test[2]),"Vietnamese maneuver "+test[0]+test[1]);
        }
        System.out.println("ROUTE_CORE_PASS "+checks+" checks");
    }
    private static NavPoint p(double lat,double lon){return new NavPoint(lat,lon,"","");}
    private static RoutePlan.Step step(String type,String modifier,double at,NavPoint p){return new RoutePlan.Step(type,modifier,"",0,at,p);}
    private static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
}
