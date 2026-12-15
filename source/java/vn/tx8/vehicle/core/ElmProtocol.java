package vn.tx8.vehicle.core;

import java.util.*;
import java.util.regex.*;

/** Mode01 live data only. No fault-clearing, coding, actuator or arbitrary-command API. */
public final class ElmProtocol {
    public static final Map<Integer,Metric> PIDS;
    static {Map<Integer,Metric> p=new LinkedHashMap<>();p.put(0x0D,Metric.SPEED);p.put(0x0C,Metric.RPM);p.put(0x05,Metric.COOLANT);p.put(0x42,Metric.VOLTAGE);p.put(0x2F,Metric.FUEL);p.put(0x04,Metric.LOAD);p.put(0x0F,Metric.INTAKE);p.put(0x11,Metric.THROTTLE);PIDS=Collections.unmodifiableMap(p);}
    private ElmProtocol(){} public static boolean isHomePid(int pid){return pid==0x0C||pid==0x05||pid==0x42||pid==0x2F;} public static String pidLabel(Metric metric){for(Map.Entry<Integer,Metric> entry:PIDS.entrySet())if(entry.getValue()==metric)return String.format(Locale.ROOT,"PID 01%02X",entry.getKey());return metric==Metric.ADAPTER_VOLTAGE?"Điện áp adapter, không phải ECU":"Không có PID chuẩn";}
    public static String request(int pid){if(!PIDS.containsKey(pid)&&pid!=0&&pid!=0x20&&pid!=0x40)throw new IllegalArgumentException("Read PID not allowed");return String.format(Locale.ROOT,"01%02X",pid);}
    public static int[] payload(String reply,int pid,int length){
        if(reply==null)return null;
        String prefix=String.format(Locale.ROOT,"41%02X",pid);
        for(String line:reply.toUpperCase(Locale.ROOT).split("[\\r\\n>]+")){
            String compact=line.replaceAll("[ \\t:]","");
            // Permit headerless frames, 11-bit/29-bit CAN headers and a single-frame length byte.
            if(!compact.matches("[0-9A-F]+"))continue;
            for(int start=0;start<=compact.length()-prefix.length()-length*2;start++){
                if(!compact.startsWith(prefix,start))continue;
                boolean header=start==0||start==2||start==3||start==5||start==8||start==10;
                if(!header)continue;
                String tail=compact.substring(start+4);
                if(tail.length()<length*2)continue;
                int[] out=new int[length];for(int i=0;i<length;i++)out[i]=Integer.parseInt(tail.substring(i*2,i*2+2),16);return out;
            }
        }return null;
    }
    public static Set<Integer> supported(String reply,int base){
        if(base!=0&&base!=0x20&&base!=0x40)throw new IllegalArgumentException("Invalid capability page");
        int[] p=payload(reply,base,4);Set<Integer> result=new HashSet<>();if(p==null)return result;
        long bits=((long)p[0]<<24)|((long)p[1]<<16)|((long)p[2]<<8)|p[3];for(int i=1;i<=32;i++)if((bits&(1L<<(32-i)))!=0)result.add(base+i);return result;
    }
    public static Double decode(String reply,int pid){
        if(!PIDS.containsKey(pid))throw new IllegalArgumentException("Read PID not allowed");int n=(pid==0x0C||pid==0x42)?2:1;int[] p=payload(reply,pid,n);if(p==null)return null;
        double value;switch(pid){case 0x0C:value=(p[0]*256+p[1])/4.0;break;case 0x42:value=(p[0]*256+p[1])/1000.0;break;case 0x05:case 0x0F:value=p[0]-40;break;case 0x2F:case 0x04:case 0x11:value=p[0]*100.0/255;break;default:value=p[0];}
        return PIDS.get(pid).accepts(value)?value:null;
    }
    public static Double adapterVoltage(String reply){if(reply==null)return null;Matcher m=Pattern.compile("(?i)(?<![0-9.])([0-9]{1,2}(?:\\.[0-9]{1,3})?)\\s*V(?![A-Z])").matcher(reply);if(!m.find())return null;double v=Double.parseDouble(m.group(1));return Metric.ADAPTER_VOLTAGE.accepts(v)?v:null;}
}
