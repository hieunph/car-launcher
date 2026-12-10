package vn.tx8.wyn;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads explicit warning labels only. Unlabelled numbers, advertisements and unknown layouts fail closed. */
public final class WynUiParser {
    private static final Pattern NUMBER=Pattern.compile("(?<![0-9+\\-])([0-9]{1,3})(?:[.,][0-9]+)?(?![0-9])");
    private static final Pattern DISTANCE=Pattern.compile("([0-9]{1,5}(?:[.,][0-9]+)?)\\s*(km|m)\\b");
    // Observed official v2.4.0/code110 small bubble: one merged Flutter description.
    private static final Pattern BUBBLE_240=Pattern.compile("^([0-9]{1,3})[ \\t]*\\r?\\n[ \\t]*km/h[ \\t]*\\r?\\n[ \\t]*([0-9]{1,3})$");
    private WynUiParser(){}
    private static String normal(String text){return Normalizer.normalize(text.replace('đ','d').replace('Đ','D'),Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).trim();}
    private static Integer number(String text){Matcher match=NUMBER.matcher(text);return match.find()?Integer.valueOf(match.group(1)):null;}
    public static WynReading parse(List<String> labels,long now){
        return parse(labels,now,false);
    }
    public static WynReading parse(List<String> labels,long now,boolean official240){
        if(labels==null||labels.size()>64)return null;
        Integer limit=null,speed=null,distance=null;String sign="";
        for(int i=0;i<labels.size();i++){
            String raw=labels.get(i);if(raw==null||raw.length()>160)continue;String text=normal(raw);
            if(text.contains("gps")&&(text.contains("mat tin hieu")||text.contains("chua")||text.contains("dang tim")||text.contains("khong co")||text.contains("lost")||text.contains("searching")))return null;
            if(text.contains("chua co vi tri")||text.contains("khong co tin hieu vi tri"))return null;
            Matcher merged=BUBBLE_240.matcher(text);
            if(official240&&merged.matches()){
                Integer observedSpeed=Integer.valueOf(merged.group(1)),observedLimit=Integer.valueOf(merged.group(2));
                if((speed!=null&&!speed.equals(observedSpeed))||(limit!=null&&!limit.equals(observedLimit)))return null;
                speed=observedSpeed;limit=observedLimit;continue;
            }
            if(text.startsWith("bien bao tiep theo:")||text.startsWith("next sign:")){int colon=raw.indexOf(':');sign=raw.substring(colon+1).trim();if(sign.length()>80)sign=sign.substring(0,80);continue;}
            String pair=text;if(number(text)==null&&i+1<labels.size()&&labels.get(i+1)!=null&&labels.get(i+1).length()<32)pair=text+" "+normal(labels.get(i+1));
            if(text.contains("gioi han toc do")||text.startsWith("gioi han:")||text.contains("speed limit")){Integer value=number(pair);if(value!=null){if(limit!=null&&!limit.equals(value))return null;limit=value;}continue;}
            if(text.startsWith("toc do")||text.startsWith("current speed")||text.startsWith("speed:")){Integer value=number(pair);if(value!=null){if(speed!=null&&!speed.equals(value))return null;speed=value;}continue;}
            if(text.startsWith("khoang cach")||text.startsWith("distance")){Matcher match=DISTANCE.matcher(pair);if(match.find()){double value=Double.parseDouble(match.group(1).replace(',','.'));distance=(int)Math.round(value*("km".equals(match.group(2))?1000:1));}}
        }
        // A coherent pair is required. Never assume any bare number on WYN is a speed limit.
        if(limit==null||speed==null)return null;
        try{return new WynReading(limit,speed,distance,sign,now);}catch(IllegalArgumentException invalid){return null;}
    }
}
