import java.util.*;
import vn.tx8.map.core.*;

public final class DetourCoreTest {
    private static int checks;
    public static void main(String[] args){
        NavPoint origin=p(0,0),stop=p(0,.005),end=p(0,.01);
        RouteCost direct=new RouteCost(Arrays.asList(origin,end),1000,600,"v1"),via=new RouteCost(Arrays.asList(origin,stop,end),1600,720,"v1");
        DetourCost extra=new DetourCost(direct,via);
        expect(extra.extraMeters==600&&extra.extraSeconds==120,"extra road distance and time use route totals");
        expect(extra.summary().contains("+600 m")&&extra.summary().contains("+2 phút"),"positive differences are signed and readable");
        DetourCost zero=new DetourCost(direct,new RouteCost(Arrays.asList(origin,stop,end),1000,600,"v1"));
        expect(zero.extraMeters==0&&zero.extraSeconds==0,"zero difference remains zero");expect(zero.summary().contains("~0 phút"),"zero does not become an invented minute");
        DetourCost negative=new DetourCost(direct,new RouteCost(Arrays.asList(origin,stop,end),900,599,"v1"));
        expect(negative.extraMeters== -100&&negative.extraSeconds== -1,"negative provider differences are preserved");
        expect(negative.summary().contains("−100 m")&&negative.summary().contains("−<1 phút"),"negative values are never silently clamped to free");
        expect(DetourCost.duration(59).equals("+<1 phút"),"subminute extra time");expect(DetourCost.duration(61).equals("+1 phút"),"minute rounding");
        expect(DetourCost.duration(3600).equals("+1 giờ 0 phút"),"long additional drive");expect(DetourCost.distance(1250).contains("1,3 km"),"Vietnamese decimal kilometers");
        expect(DetourCost.distance(.5).equals("~0 m"),"rounding tiny road differences");
        for(double invalid:new double[]{-1,Double.NaN,Double.POSITIVE_INFINITY,1e100}){
            reject(()->new RouteCost(Arrays.asList(origin,end),invalid,100,""),"invalid distance");
            reject(()->new RouteCost(Arrays.asList(origin,end),100,invalid,""),"invalid duration");
        }
        reject(()->new RouteCost(Collections.singletonList(origin),1,1,""),"missing destination");
        reject(()->new RouteCost(Arrays.asList(origin,null),1,1,""),"missing waypoint");
        reject(()->new RouteCost(Collections.nCopies(9,origin),1,1,""),"too many waypoints");
        reject(()->new DetourCost(direct,direct),"via must insert exactly one stop");
        reject(()->new DetourCost(direct,new RouteCost(Arrays.asList(origin,stop,end),1100,610,"v2")),"different road data snapshots rejected");
        reject(()->new DetourCost(direct,new RouteCost(Arrays.asList(p(.0004,0),stop,end),1100,610,"v1")),"different snapped origin rejected");
        reject(()->new DetourCost(direct,new RouteCost(Arrays.asList(origin,stop,p(.0004,.01)),1100,610,"v1")),"different snapped destination rejected");
        expect(new DetourCost(direct,new RouteCost(Arrays.asList(p(.0001,0),stop,end),1100,610,"v1")).extraMeters==100,"minor snapping tolerance accepted");
        NavPoint finalStop=p(0,.02);RouteCost ordered=new RouteCost(Arrays.asList(origin,end,finalStop),2000,900,"");
        expect(new DetourCost(ordered,new RouteCost(Arrays.asList(origin,stop,end,finalStop),2400,1000,"")).extraSeconds==100,"all remaining stops are included");
        reject(()->new DetourCost(ordered,new RouteCost(Arrays.asList(origin,stop,finalStop,end),2400,1000,"")),"reordered remaining stops cannot be compared");
        try{direct.snapped.add(stop);throw new AssertionError("mutable cost route");}catch(UnsupportedOperationException good){checks++;}
        for(double invalid:new double[]{Double.NaN,Double.NEGATIVE_INFINITY}){reject(()->DetourCost.distance(invalid),"invalid display distance");reject(()->DetourCost.duration(invalid),"invalid display time");}
        reject(()->new RouteCost(Arrays.asList(origin,end),1000,0,""),"positive drive cannot have zero duration");
        expect(new RouteCost(Arrays.asList(origin,origin),0,0,"").seconds==0,"coincident zero journey is valid");
        expect(DetourCost.totalDuration(0).equals("~0 phút"),"zero baseline total stays zero");
        expect(DetourCost.totalDuration(25).equals("<1 phút"),"short drive total");
        System.out.println("DETOUR_CORE_PASS "+checks+" checks");
    }
    static NavPoint p(double lat,double lon){return new NavPoint(lat,lon,"","");}
    static void expect(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
    static void reject(Runnable action,String message){try{action.run();throw new AssertionError(message);}catch(IllegalArgumentException good){checks++;}}
}
