package vn.tx8.map;

import android.content.*;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.json.*;
import vn.tx8.map.core.*;

/** Small, explicit Overpass queries. One transport at a time, bounded response and 24h cache. */
public final class PoiDataClient {
    public static final String DEFAULT="https://maps.vk.com/osm/tools/overpass/api/interpreter";
    private static final Semaphore SLOT=new Semaphore(1,true);
    private static long lastRequest,nextAllowed;
    private final SharedPreferences settings,cache;
    public PoiDataClient(Context context){settings=context.getSharedPreferences("tx8_map_services",0);cache=context.getSharedPreferences("tx8_poi_cache",0);}
    public String endpoint(){return settings.getString("overpass",DEFAULT);}
    public void setEndpoint(String value){settings.edit().putString("overpass",validateEndpoint(value)).commit();}
    public static String validateEndpoint(String text){
        try{URI uri=new URI(text.trim());if(!uri.getScheme().equalsIgnoreCase("https")||uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null)throw new Exception();return uri.toASCIIString();}
        catch(Exception e){throw new IllegalArgumentException("Overpass phải là URL HTTPS đầy đủ tới /api/interpreter, không chứa tài khoản hoặc tham số");}
    }
    public Result search(PoiArea area,String category,MapDataClient.Request request)throws Exception{
        String query=area.query(category),endpoint=endpoint(),key=cacheKey(endpoint,query);request.check();
        try{
            JSONObject value=new JSONObject(cache.getString(key,"{}"));long at=value.getLong("at"),age=System.currentTimeMillis()-at;
            if(age>=0&&age<=86400000L&&endpoint.equals(value.getString("endpoint"))&&query.equals(value.getString("query"))){
                Result result=parse(value.getString("body"),area,category,at,true);request.check();return result;
            }
        }catch(Exception ignored){request.check();cache.edit().remove(key).apply();}
        boolean acquired=false;
        try{
            while(!SLOT.tryAcquire(100,TimeUnit.MILLISECONDS))request.check();acquired=true;request.check();
            long now=SystemClock.elapsedRealtime();if(now<nextAllowed)throw new IOException("Nguồn tiện ích đang giới hạn yêu cầu. Hãy thử lại sau một phút.");
            while((now=SystemClock.elapsedRealtime())-lastRequest<2000){request.check();Thread.sleep(100);}lastRequest=now;
            HttpURLConnection connection=(HttpURLConnection)new URL(endpoint).openConnection();request.attach(connection);
            try{
                request.check();connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(12000);connection.setReadTimeout(28000);
                connection.setRequestProperty("User-Agent","MGHome/0.14.0 (https://github.com/hieunph/car-launcher)");
                connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
                byte[] body=("data="+URLEncoder.encode(query,"UTF-8")).getBytes(StandardCharsets.UTF_8);connection.setFixedLengthStreamingMode(body.length);
                try(OutputStream out=connection.getOutputStream()){out.write(body);}request.check();int status=connection.getResponseCode();
                if(status==429||status==503||status==504){long delay=status==429?60000:30000;try{delay=Math.max(delay,Math.min(300000,Long.parseLong(connection.getHeaderField("Retry-After"))*1000));}catch(Exception ignored){}nextAllowed=SystemClock.elapsedRealtime()+delay;
                    throw new IOException(status==429?"Nguồn tiện ích đang giới hạn yêu cầu. Hãy thử lại sau một phút.":"Nguồn tiện ích đang bận. Hãy thử lại sau.");}
                if(status<200||status>=300)throw new IOException("Chưa truy cập được nguồn tiện ích (HTTP "+status+")");
                String type=connection.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).contains("json"))throw new IOException("Nguồn tiện ích trả nội dung không hợp lệ");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){request.check();if(bytes.size()+n>2*1024*1024)throw new IOException("Kết quả quá lớn. Thử phạm vi nhỏ hơn.");bytes.write(buffer,0,n);}}
                String json=new String(bytes.toByteArray(),StandardCharsets.UTF_8);long at=System.currentTimeMillis();Result result=parse(json,area,category,at,false);request.check();
                if(json.length()<400000){if(cache.getAll().size()>=8){String oldest=null;long time=Long.MAX_VALUE;for(String item:cache.getAll().keySet())try{long t=new JSONObject(cache.getString(item,"{}")).optLong("at",0);if(t<time){time=t;oldest=item;}}catch(Exception ignored){}if(oldest!=null)cache.edit().remove(oldest).apply();}
                    cache.edit().putString(key,new JSONObject().put("at",at).put("endpoint",endpoint).put("query",query).put("body",json).toString()).apply();}
                return result;
            }finally{request.attach(null);connection.disconnect();}
        }finally{if(acquired)SLOT.release();}
    }
    public static String cacheKey(String endpoint,String query)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest((endpoint+"\n"+query).getBytes(StandardCharsets.UTF_8));StringBuilder key=new StringBuilder();for(byte b:digest)key.append(String.format(Locale.ROOT,"%02x",b&255));return key.toString();
    }
    public static Result parse(String text,PoiArea area,String category,long fetchedAt,boolean cached)throws Exception{
        area.query(category);JSONObject root=new JSONObject(text);if(!root.optString("remark","").trim().isEmpty())throw new IOException("Nguồn tiện ích chưa trả đủ dữ liệu. Hãy thử lại sau.");
        JSONArray elements=root.getJSONArray("elements");if(elements.length()>2000)throw new IOException("Kết quả tiện ích quá lớn");List<Poi> items=new ArrayList<>();Set<String> ids=new HashSet<>();int count=0;long total=0;
        for(int i=0;i<elements.length();i++){
            JSONObject e=elements.optJSONObject(i);if(e==null)continue;String type=e.optString("type","");
            if(type.equals("count")){total=e.optJSONObject("tags")==null?0:e.getJSONObject("tags").optLong("total",0);continue;}
            if(++count>301)continue;
            try{
                if(!type.equals("node")&&!type.equals("way")&&!type.equals("relation"))continue;long number=e.getLong("id");if(number<=0)continue;String id=type+"/"+number;if(!ids.add(id))continue;
                JSONObject tags=e.getJSONObject("tags");String amenity=tags.optString("amenity","");if(!amenity.equals("fuel")&&!amenity.equals("parking"))continue;if(!category.equals("all")&&!category.equals(amenity))continue;
                if(restricted(tags,"access")||restricted(tags,"motorcar")||restricted(tags,"motor_vehicle")||restricted(tags,"vehicle")||tags.optString("disused").equals("yes")||tags.optString("abandoned").equals("yes")||tags.has("disused:amenity")||tags.has("abandoned:amenity")||tags.optString("construction").equals("yes")||tags.optString("capacity:cars").equals("0"))continue;
                boolean center=!type.equals("node");JSONObject pos=center?e.getJSONObject("center"):e;
                String name=first(tags,"name:vi","name","brand","operator");if(name.isEmpty())name=amenity.equals("fuel")?"Cây xăng":"Bãi đỗ";
                StringBuilder address=new StringBuilder();for(String key:new String[]{"addr:housenumber","addr:street","addr:suburb","addr:city"}){String value=clean(tags.optString(key,""),120);if(!value.isEmpty()){if(address.length()>0)address.append(", ");address.append(value);}}
                NavPoint point=new NavPoint(pos.getDouble("lat"),pos.getDouble("lon"),clean(name,150),address.toString());PoiArea.Hit hit=area.hit(point);if(hit==null)continue;
                Poi poi=new Poi(id,amenity,point,clean(tags.optString("opening_hours",""),180),clean(tags.optString("fee",""),30),clean(tags.optString("access",""),30),hit,center);
                boolean duplicate=false;for(Poi old:items)if(old.category.equals(amenity)&&old.point.title().equalsIgnoreCase(point.title())&&!name.equals("Cây xăng")&&!name.equals("Bãi đỗ")&&NavPoint.distance(old.point,point)<35){duplicate=true;break;}
                if(!duplicate)items.add(poi);
            }catch(Exception ignored){}
        }
        items.sort((a,b)->{int order=Double.compare(area.alongRoute?a.ahead:a.distance,area.alongRoute?b.ahead:b.distance);return order!=0?order:a.id.compareTo(b.id);});
        boolean limited=total>300||count>=301||items.size()>20;if(items.size()>20)items=new ArrayList<>(items.subList(0,20));
        return new Result(items,fetchedAt,cached,limited);
    }
    private static boolean restricted(JSONObject tags,String key){String value=tags.optString(key,"").toLowerCase(Locale.ROOT);return value.equals("no")||value.equals("private")||value.equals("permit")||value.equals("military");}
    private static String first(JSONObject tags,String...keys){for(String key:keys){String value=clean(tags.optString(key,""),150);if(!value.isEmpty())return value;}return "";}
    private static String clean(String value,int max){return value.replaceAll("[\\p{Cntrl}]"," ").trim().substring(0,Math.min(max,value.replaceAll("[\\p{Cntrl}]"," ").trim().length()));}
    public static final class Result {public final List<Poi> items;public final long fetchedAt;public final boolean cached,limited;
        Result(List<Poi> items,long at,boolean cached,boolean limited){this.items=Collections.unmodifiableList(new ArrayList<>(items));fetchedAt=at;this.cached=cached;this.limited=limited;}}
}
