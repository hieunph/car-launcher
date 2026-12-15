package vn.tx8.map.core;

import java.util.Locale;

public final class NavPoint {
    public final double latitude, longitude;
    public final String name, address;
    public NavPoint(double latitude,double longitude,String name,String address) {
        if(!valid(latitude,longitude))throw new IllegalArgumentException("Tọa độ không hợp lệ");
        this.latitude=latitude;this.longitude=longitude;
        this.name=name==null?"":name;this.address=address==null?"":address;
    }
    public static boolean valid(double lat,double lon){return Double.isFinite(lat)&&Double.isFinite(lon)&&Math.abs(lat)<=90&&Math.abs(lon)<=180;}
    public String coordinates(){return String.format(Locale.US,"%.5f, %.5f",latitude,longitude);}
    public String title(){return name.isEmpty()?coordinates():name;}
    public static NavPoint parse(String text){
        if(text==null)return null;
        String[] parts=text.trim().replaceFirst("(?i)^geo:","").split(",");
        if(parts.length!=2)return null;
        try{return new NavPoint(Double.parseDouble(parts[0].trim()),Double.parseDouble(parts[1].trim()),"Tọa độ đã nhập","");}
        catch(IllegalArgumentException error){return null;}
    }
    public static double distance(NavPoint a,NavPoint b){
        double x=Math.toRadians(b.latitude-a.latitude),y=Math.toRadians(b.longitude-a.longitude);
        double h=Math.sin(x/2)*Math.sin(x/2)+Math.cos(Math.toRadians(a.latitude))*Math.cos(Math.toRadians(b.latitude))*Math.sin(y/2)*Math.sin(y/2);
        return 6371008.8*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
    }
}
