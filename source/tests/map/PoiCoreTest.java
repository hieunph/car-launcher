import java.util.*;
import vn.tx8.map.core.*;

public final class PoiCoreTest {
    static int checks;
    public static void main(String[] args){
        NavPoint a=p(0,0),b=p(0,.05);RoutePlan shortRoute=route(a,b);
        PoiArea all=PoiArea.along(shortRoute,0);
        expect(all.alongRoute,"along route mode");expect(all.queryPoints.size()<=63,"bounded polyline samples");
        expect(Math.abs(all.end-shortRoute.geometryMeters)<.01,"short route includes endpoint");
        expect(all.hit(p(.005,.025))!=null,"within corridor accepted");expect(all.hit(p(.01,.025))==null,"outside corridor rejected");
        expect(all.hit(p(0,.025)).ahead>2700&&all.hit(p(0,.025)).ahead<2900,"position ahead derives from route geometry");
        PoiArea next=PoiArea.along(shortRoute,2500);
        expect(next.hit(p(0,.01))==null,"already passed stop rejected");
        expect(next.hit(p(0,.03))!=null&&next.hit(p(0,.03)).ahead<1000,"next stop ranked from current progress");
        expect(next.hit(p(0,.049)).ahead>next.hit(p(0,.03)).ahead,"ranking follows upcoming route order");
        RoutePlan longRoute=route(p(0,0),p(0,3));PoiArea window=PoiArea.along(longRoute,100000);
        expect(Math.abs(window.start-100000)<.01&&Math.abs(window.end-130000)<.01,"long route clips to next 30km");
        expect(window.queryPoints.size()==61,"long query remains small");
        expect(window.hit(p(0,1))!=null,"in-window point accepted");expect(window.hit(p(0,2))==null,"beyond search horizon rejected");
        expect(PoiArea.along(shortRoute,-100).start==0,"negative start clamped");
        PoiArea atEnd=PoiArea.along(shortRoute,999999);expect(atEnd.queryPoints.size()==1&&atEnd.end==atEnd.start,"end of route uses a point query");
        PoiArea near=PoiArea.near(new NavPoint(10,106,"Tên riêng không gửi đi",""));expect(!near.alongRoute,"near destination mode");
        expect(near.hit(p(10,106.01))!=null,"near-destination point accepted");expect(near.hit(p(10,106.03))==null,"outside destination radius rejected");
        expect(!near.query("all").contains("Tên riêng"),"query contains geometry, no saved labels");
        expect(near.query("fuel").contains("^(fuel)$"),"fuel tag filter");expect(near.query("parking").contains("^(parking)$"),"parking tag filter");
        expect(near.query("all").contains("fuel|parking")&&near.query("all").contains("out center 301;out count;"),"bounded combined query with count");
        expect(window.query("all").length()<2500,"POST body has bounded geometry");
        expect(window.query("all").contains("[timeout:20][maxsize:33554432]"),"bounded server resources");
        expect(window.query("all").contains("around:1100"),"request corridor includes sampling margin");
        expect(near.query("all").contains("around:2000"),"destination radius is explicit");
        for(Runnable bad:new Runnable[]{()->PoiArea.near(null),()->PoiArea.along(null,0),()->PoiArea.along(shortRoute,Double.NaN),()->near.query("parking\"];out;"),()->near.query("hotel")}){
            try{bad.run();throw new AssertionError("invalid search accepted");}catch(IllegalArgumentException good){checks++;}
        }
        PoiArea dateline=PoiArea.along(route(p(0,179.99),p(0,-179.99)),0);
        expect(dateline.hit(p(0,180))!=null&&dateline.hit(p(0,180)).distance<1,"dateline projection follows shortest arc");
        for(NavPoint q:dateline.queryPoints)expect(NavPoint.valid(q.latitude,q.longitude)&&Math.abs(q.longitude)>179,"dateline samples normalized");
        try{window.queryPoints.add(a);throw new AssertionError("mutable query");}catch(UnsupportedOperationException good){checks++;}
        System.out.println("POI_CORE_PASS "+checks+" checks");
    }
    static RoutePlan route(NavPoint a,NavPoint b){double m=NavPoint.distance(a,b);return new RoutePlan(Arrays.asList(a,b),Arrays.asList(new RoutePlan.Step("depart","straight","",0,0,a),new RoutePlan.Step("arrive","straight","",0,m,b)),m,m/10);}
    static NavPoint p(double lat,double lon){return new NavPoint(lat,lon,"","");}
    static void expect(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
}
