package vn.tx8.map.core;

/** Projects GPS onto the route; never advances from clock time or interpolated GPS. */
public final class RouteProgress {
    private final RoutePlan route;
    private int segment;
    private double furthest;
    public RouteProgress(RoutePlan route){this.route=route;}
    public Reading update(NavPoint fix,double accuracy){
        Projection p=project(fix,Math.max(0,segment-6),Math.min(route.points.size()-2,segment+120));
        if(p.distance>100)p=project(fix,0,route.points.size()-2);
        double threshold=Math.max(60,accuracy*2.5);
        boolean offRoute=p.distance>threshold||furthest-p.along>Math.max(80,accuracy*3);
        if(!offRoute){segment=p.segment;furthest=Math.max(furthest,p.along);}
        double along=Math.min(route.meters,furthest/route.geometryMeters*route.meters);
        RoutePlan.Step next=null,then=null;
        for(RoutePlan.Step step:route.steps){
            if("depart".equals(step.type))continue;
            if(next==null){
                if(step.atMeters>along+5||"arrive".equals(step.type))next=step;
            }else{
                if(!"arrive".equals(step.type)&&step.atMeters-next.atMeters<=150)then=step;
                break;
            }
        }
        double remaining=Math.max(0,route.meters-along);
        boolean arrival=!offRoute&&accuracy<=35&&remaining<80&&NavPoint.distance(fix,route.points.get(route.points.size()-1))<=35;
        return new Reading(remaining,route.seconds*remaining/route.meters,p.distance,next,then,
                next==null?remaining:Math.max(0,next.atMeters-along),offRoute,arrival);
    }
    private Projection project(NavPoint fix,int from,int to){
        Projection best=new Projection();best.distance=Double.POSITIVE_INFINITY;best.score=Double.POSITIVE_INFINITY;
        double latitude=Math.toRadians(fix.latitude),scale=Math.max(.000001,Math.cos(latitude));
        for(int i=from;i<=to;i++){
            NavPoint a=route.points.get(i),b=route.points.get(i+1);
            double ax=longitudeDelta(a.longitude-fix.longitude)*scale*111195,ay=(a.latitude-fix.latitude)*111195;
            double bx=longitudeDelta(b.longitude-fix.longitude)*scale*111195,by=(b.latitude-fix.latitude)*111195;
            double dx=bx-ax,dy=by-ay,len=dx*dx+dy*dy;
            double t=len<.000001?0:Math.max(0,Math.min(1,-(ax*dx+ay*dy)/len));
            double distance=Math.hypot(ax+t*dx,ay+t*dy);
            double along=route.cumulative[i]+t*(route.cumulative[i+1]-route.cumulative[i]);
            double score=distance+Math.min(100,Math.max(0,furthest-along-20)*.1);
            if(score<best.score){best.score=score;best.distance=distance;best.segment=i;best.along=along;}
        }
        return best;
    }
    private static double longitudeDelta(double value){return value>180?value-360:value< -180?value+360:value;}
    private static final class Projection{double distance,along,score;int segment;}
    public static final class Reading {
        public final double remainingMeters,remainingSeconds,lateralMeters,nextMeters;
        public final RoutePlan.Step next,then;
        public final boolean offRoute,arrival;
        Reading(double m,double s,double lateral,RoutePlan.Step next,RoutePlan.Step then,double nextMeters,boolean off,boolean arrival){
            remainingMeters=m;remainingSeconds=s;lateralMeters=lateral;this.next=next;this.then=then;this.nextMeters=nextMeters;offRoute=off;this.arrival=arrival;
        }
    }
}
