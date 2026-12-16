package vn.tx8.map;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RoutePlan;
import vn.tx8.map.core.RouteCost;

/** Online services are replaceable without an APK update. No automatic search requests. */
public final class MapDataClient {
    public static final String PHOTON="https://photon.komoot.io/api/";
    public static final String OSRM="https://routing.openstreetmap.de/routed-car/route/v1/driving/";
    private static final String VALHALLA="https://valhalla1.openstreetmap.de/route?json=";
    private static final Object RATE_LOCK=new Object();
    private static long lastRequest,nextAllowed;
    private final SharedPreferences settings,cache,costCache;
    public MapDataClient(Context context){settings=context.getSharedPreferences("tx8_map_services",0);cache=context.getSharedPreferences("tx8_map_cache",0);costCache=context.getSharedPreferences("tx8_detour_cache",0);}
    public String searchEndpoint(){return settings.getString("photon",PHOTON);}
    public String routeEndpoint(){return settings.getString("osrm",OSRM);}
    public boolean avoidTolls(){return settings.getBoolean("avoid_tolls",false);}
    public boolean avoidMotorways(){return settings.getBoolean("avoid_motorways",false);}
    public void setRoadOptions(boolean tolls,boolean motorways){
        settings.edit().putBoolean("avoid_tolls",tolls).putBoolean("avoid_motorways",motorways).apply();
    }
    public String routeIdentity(){return routeEndpoint()+"|"+avoidTolls()+"|"+avoidMotorways();}
    public void setEndpoints(String search,String route){settings.edit().putString("photon",endpoint(search)).putString("osrm",endpoint(route)).commit();cache.edit().clear().apply();}
    public static String endpoint(String value){
        try{URI uri=new URI(value.trim());if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null)throw new Exception();
            return uri.toASCIIString().endsWith("/")?uri.toASCIIString():uri.toASCIIString()+"/";
        }catch(Exception error){throw new IllegalArgumentException("Địa chỉ máy chủ phải là HTTPS, không chứa tài khoản hoặc tham số");}
    }
    public List<NavPoint> search(String query,NavPoint center,Request request)throws Exception{
        String url=searchEndpoint()+"?q="+URLEncoder.encode(query,"UTF-8")+"&limit=6&lat="+(Math.round(center.latitude*100)/100.0)+"&lon="+(Math.round(center.longitude*100)/100.0)+"&location_bias_scale=0.2";
        return parsePlaces(fetch(url,request,24*60*60*1000L));
    }
    public RoutePlan route(NavPoint from,NavPoint to,Request request)throws Exception{return routes(from,to,false,request).get(0);}
    public List<RoutePlan> routes(NavPoint from,NavPoint to,boolean alternatives,Request request)throws Exception{
        String coordinates=String.format(Locale.US,"%.6f,%.6f;%.6f,%.6f",from.longitude,from.latitude,to.longitude,to.latitude);
        boolean tolls=avoidTolls(),motorways=avoidMotorways();
        String address=tolls||motorways?valhallaUrl(java.util.Arrays.asList(from,to),tolls,motorways,alternatives,false):
                routeEndpoint()+coordinates+"?overview=full&geometries=geojson&steps=true&alternatives="+alternatives+"&radiuses=250;250";
        List<RoutePlan> plans=parseRoutes(fetch(address,request,5*60*1000,cache,16,true));
        List<RoutePlan> valid=new ArrayList<>();
        for(RoutePlan plan:plans)if(NavPoint.distance(from,plan.points.get(0))<=300&&NavPoint.distance(to,plan.points.get(plan.points.size()-1))<=300)valid.add(plan);
        if(valid.isEmpty())throw new IOException("Điểm đã chọn quá xa đường ô tô. Chọn điểm gần đường hơn.");
        return valid;
    }
    public RouteCost measure(List<NavPoint> stops,Request request)throws Exception{
        boolean tolls=avoidTolls(),motorways=avoidMotorways();
        String address=tolls||motorways?valhallaUrl(stops,tolls,motorways,false,true):costUrl(routeEndpoint(),stops);
        try{return parseCost(fetch(address,request,120000,costCache,24,true),stops);}
        catch(Exception error){if(!request.cancelled())costCache.edit().remove(Integer.toHexString(address.hashCode())).apply();throw error;}
    }
    static String valhallaUrl(List<NavPoint> stops,boolean tolls,boolean motorways,boolean alternatives,boolean costOnly)throws Exception{
        if(stops==null||stops.size()<2||stops.size()>8)throw new IllegalArgumentException("Hành trình cần từ 2 đến 8 điểm");
        JSONArray locations=new JSONArray();
        for(NavPoint point:stops)locations.put(new JSONObject().put("lat",point.latitude).put("lon",point.longitude).put("search_cutoff",250));
        JSONObject auto=new JSONObject().put("exclude_tolls",tolls).put("exclude_highways",motorways);
        JSONObject request=new JSONObject().put("locations",locations).put("costing","auto")
                .put("costing_options",new JSONObject().put("auto",auto)).put("format","osrm")
                .put("shape_format","geojson").put("alternates",alternatives?1:0);
        if(costOnly)request.put("directions_type","none").put("generalize",20);
        else request.put("turn_lanes",true);
        return VALHALLA+URLEncoder.encode(request.toString(),"UTF-8");
    }
    public static String costUrl(String endpoint,List<NavPoint> stops){
        if(stops==null||stops.size()<2||stops.size()>8)throw new IllegalArgumentException("Hành trình cần từ2 đến8 điểm");
        StringBuilder coordinates=new StringBuilder(),radii=new StringBuilder();for(NavPoint p:stops){if(p==null)throw new IllegalArgumentException("Thiếu điểm trong hành trình");if(coordinates.length()>0){coordinates.append(';');radii.append(';');}coordinates.append(String.format(Locale.US,"%.6f,%.6f",p.longitude,p.latitude));radii.append("250");}
        return endpoint+coordinates+"?overview=false&steps=false&alternatives=false&continue_straight=false&radiuses="+radii;
    }
    public static RouteCost parseCost(String text,List<NavPoint> requested)throws Exception{
        if(requested==null||requested.size()<2||requested.size()>8)throw new IOException("Hành trình so sánh không hợp lệ");
        JSONObject root=new JSONObject(text);if(!"Ok".equals(root.optString("code")))throw new IOException("Chưa tìm được đường ô tô qua điểm này");
        JSONArray choices=root.getJSONArray("routes"),waypoints=root.getJSONArray("waypoints");
        if(choices.length()!=1||waypoints.length()!=requested.size())throw new IOException("Máy chủ chưa trả đúng các điểm cần so sánh");
        JSONObject route=choices.getJSONObject(0);JSONArray legs=route.getJSONArray("legs");if(legs.length()!=requested.size()-1)throw new IOException("Thiếu chặng trong tuyến so sánh");
        double m=route.getDouble("distance"),sec=route.getDouble("duration"),sumM=0,sumS=0;
        for(int i=0;i<legs.length();i++){JSONObject leg=legs.getJSONObject(i);double lm=leg.getDouble("distance"),ls=leg.getDouble("duration");if(!Double.isFinite(lm)||!Double.isFinite(ls)||lm<0||ls<0||(lm>1&&ls==0))throw new IOException("Số liệu chặng chưa hợp lệ");sumM+=lm;sumS+=ls;}
        if(!Double.isFinite(m)||!Double.isFinite(sec)||Math.abs(sumM-m)>Math.max(2,m*.001)||Math.abs(sumS-sec)>Math.max(1,sec*.001))throw new IOException("Tổng các chặng không khớp tuyến");
        List<NavPoint> snapped=new ArrayList<>();for(int i=0;i<waypoints.length();i++){JSONArray c=waypoints.getJSONObject(i).getJSONArray("location");NavPoint point=new NavPoint(c.getDouble(1),c.getDouble(0),"","");if(NavPoint.distance(point,requested.get(i))>300)throw new IOException("Điểm quá xa đường ô tô. Chọn gần cổng vào hơn.");snapped.add(point);}
        return new RouteCost(snapped,m,sec,root.optString("data_version",""));
    }
    private String fetch(String address,Request request,long maxAge)throws Exception{return fetch(address,request,maxAge,cache,16,false);}
    private String fetch(String address,Request request,long maxAge,SharedPreferences store,int limit,boolean routing)throws Exception{
        request.check();String key=Integer.toHexString(address.hashCode());
        String entry=store.getString(key,null);
        if(entry!=null){try{JSONObject c=new JSONObject(entry);long age=System.currentTimeMillis()-c.getLong("at");if(address.equals(c.getString("url"))&&age>=0&&age<maxAge){request.check();return c.getString("body");}}catch(Exception ignored){}}
        synchronized(RATE_LOCK){
            if(android.os.SystemClock.elapsedRealtime()<nextAllowed)throw new IOException("Dịch vụ đang giới hạn yêu cầu. Vui lòng thử lại sau một phút.");
            long wait=1500-(android.os.SystemClock.elapsedRealtime()-lastRequest);
            while(wait>0){request.check();Thread.sleep(Math.min(wait,100));wait=1500-(android.os.SystemClock.elapsedRealtime()-lastRequest);}
            lastRequest=android.os.SystemClock.elapsedRealtime();
        }
        request.check();HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();request.connection=connection;
        try{
            request.check();
            connection.setConnectTimeout(12000);connection.setReadTimeout(18000);connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent","MGHome/0.17.0 (https://github.com/hieunph/car-launcher)");
            connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("Accept-Language","vi,en;q=0.8");
            int code=connection.getResponseCode();request.check();
            if(code==429){long backoff=60000;try{backoff=Math.max(60000,Math.min(300000,Long.parseLong(connection.getHeaderField("Retry-After"))*1000));}catch(Exception ignored){}
                synchronized(RATE_LOCK){nextAllowed=android.os.SystemClock.elapsedRealtime()+backoff;}
                throw new IOException("Dịch vụ đang giới hạn yêu cầu. Vui lòng thử lại sau một phút.");}
            if(routing&&code==400){
                String problem="";
                try(InputStream stream=connection.getErrorStream()){
                    if(stream!=null){byte[] bytes=new byte[2048];int size=stream.read(bytes);
                        if(size>0)problem=new JSONObject(new String(bytes,0,size,StandardCharsets.UTF_8)).optString("code");}
                }catch(org.json.JSONException ignored){}
                if("NoRoute".equals(problem))throw new IOException("Không tìm được tuyến với tùy chọn hiện tại. Kiểm tra điểm đi, điểm đến hoặc đổi tùy chọn tuyến.");
                if("NoSegment".equals(problem))throw new IOException("Điểm đi hoặc điểm đến ở xa đường ô tô. Chọn lại điểm gần đường.");
            }
            if(code<200||code>=300)throw new IOException("Dịch vụ chưa sẵn sàng (HTTP "+code+"). Thử lại hoặc đổi máy chủ trong Nguồn bản đồ.");
            String type=connection.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).contains("json"))throw new IOException("Máy chủ trả về nội dung không hợp lệ");
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){request.check();if(output.size()+n>4*1024*1024)throw new IOException("Tuyến đường quá lớn, hãy chọn điểm gần hơn");output.write(buffer,0,n);}}
            String body=new String(output.toByteArray(),StandardCharsets.UTF_8);request.check();
            JSONObject json=new JSONObject(body);
            if((json.has("features")||"Ok".equals(json.optString("code")))&&body.length()<200000){
                if(store.getAll().size()>=limit){
                    String oldest=null;long at=Long.MAX_VALUE;for(String item:store.getAll().keySet())try{long t=new JSONObject(store.getString(item,"{}")).optLong("at",0);if(t<at){at=t;oldest=item;}}catch(Exception ignored){oldest=item;break;}
                    if(oldest!=null)store.edit().remove(oldest).apply();
                }
                store.edit().putString(key,new JSONObject().put("url",address).put("at",System.currentTimeMillis()).put("body",body).toString()).apply();
            }
            return body;
        }finally{request.connection=null;connection.disconnect();}
    }
    public static List<NavPoint> parsePlaces(String text)throws Exception{
        JSONArray features=new JSONObject(text).getJSONArray("features");List<NavPoint> results=new ArrayList<>();
        for(int i=0;i<Math.min(20,features.length());i++){
            try{JSONObject feature=features.getJSONObject(i),geometry=feature.getJSONObject("geometry");if(!"Point".equals(geometry.optString("type")))continue;
                JSONArray c=geometry.getJSONArray("coordinates");JSONObject p=feature.getJSONObject("properties");
                String name=p.optString("name",p.optString("street","Địa điểm"));StringBuilder address=new StringBuilder();
                for(String field:new String[]{"housenumber","street","district","city","state","country"}){String v=p.optString(field,"");if(!v.isEmpty()&&!v.equals(name)){if(address.length()>0)address.append(", ");address.append(v);}}
                NavPoint point=new NavPoint(c.getDouble(1),c.getDouble(0),name,address.toString());boolean duplicate=false;
                for(NavPoint existing:results)if(existing.title().equals(point.title())&&NavPoint.distance(existing,point)<30){duplicate=true;break;}
                if(!duplicate)results.add(point);
            }catch(Exception ignored){}
        }return results;
    }
    public static RoutePlan parseRoute(String text)throws Exception{return parseRoutes(text).get(0);}
    public static List<RoutePlan> parseRoutes(String text)throws Exception{
        JSONObject root=new JSONObject(text);
        if(!"Ok".equals(root.optString("code")))throw new IOException("Không tìm được tuyến ô tô giữa hai điểm này");
        JSONArray choices=root.getJSONArray("routes");if(choices.length()==0)throw new IOException("Không có tuyến ô tô phù hợp");
        List<RoutePlan> plans=new ArrayList<>();
        for(int i=0;i<Math.min(3,choices.length());i++)plans.add(parsePlan(choices.getJSONObject(i)));
        return plans;
    }
    private static RoutePlan parsePlan(JSONObject route)throws Exception{
        JSONObject geometry=route.getJSONObject("geometry");
        if(!"LineString".equals(geometry.optString("type")))throw new IOException("Hình học tuyến đường không hợp lệ");
        JSONArray coordinates=geometry.getJSONArray("coordinates");
        if(coordinates.length()>50000)throw new IOException("Tuyến quá dài để hiển thị");List<NavPoint> points=new ArrayList<>();
        for(int i=0;i<coordinates.length();i++){JSONArray c=coordinates.getJSONArray(i);points.add(new NavPoint(c.getDouble(1),c.getDouble(0),"",""));}
        List<RoutePlan.Step> steps=new ArrayList<>();double at=0;JSONArray legs=route.getJSONArray("legs");
        for(int l=0;l<legs.length();l++){JSONArray list=legs.getJSONObject(l).getJSONArray("steps");
            for(int i=0;i<list.length();i++){if(steps.size()>=5000)throw new IOException("Tuyến có quá nhiều chỉ dẫn");JSONObject step=list.getJSONObject(i),m=step.getJSONObject("maneuver");JSONArray c=m.getJSONArray("location");
                double distance=step.getDouble("distance");if(!Double.isFinite(distance)||distance<0)throw new IOException("Chỉ dẫn tuyến không hợp lệ");
                JSONArray intersections=step.optJSONArray("intersections");
                JSONObject junction=intersections==null?null:intersections.optJSONObject(0);
                JSONArray lanes=junction==null?null:junction.optJSONArray("lanes");
                int count=lanes==null||lanes.length()>12?0:lanes.length();
                List<Integer> recommended=new ArrayList<>();
                for(int lane=0;lane<count;lane++){
                    JSONObject option=lanes.optJSONObject(lane);
                    if(option!=null&&option.optBoolean("valid",false))recommended.add(lane+1);
                }
                String road=step.optString("name","");
                String signs=step.optString("destinations","");
                String type=m.optString("type","continue");
                steps.add(new RoutePlan.Step(type,m.optString("modifier","straight"),road.isEmpty()?step.optString("ref",""):road,
                        m.optInt("exit",0),at,new NavPoint(c.getDouble(1),c.getDouble(0),"",""),
                        step.optString("exits",""),signs,count,recommended));
                at+=distance;
            }
        }
        if(steps.isEmpty()||steps.size()>5000)throw new IOException("Tuyến thiếu chỉ dẫn");
        double total=route.getDouble("distance");
        if(Math.abs(at-total)>Math.max(20,total*.05))throw new IOException("Khoảng cách các bước không khớp tuyến");
        return new RoutePlan(points,steps,route.getDouble("distance"),route.getDouble("duration"));
    }
    public static final class Request{
        private volatile boolean cancelled;private volatile HttpURLConnection connection;
        void attach(HttpURLConnection value){connection=value;if(cancelled&&value!=null)value.disconnect();}
        public void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
        public void check()throws IOException{if(cancelled)throw new IOException("Đã hủy yêu cầu");}
        public boolean cancelled(){return cancelled;}
    }
}
