package vn.tx8.vehicle.core;

import java.util.Arrays;

/** Profile-gated TX8 scalar reader. A session cannot publish into a later connection. */
public final class MgHsCanReader {
    public interface Listener {void profile(int id);void door(int index,int state);}
    private final TelemetryStore store;private final long token;private final Listener listener;
    private int profile,unit=-1;
    private int fan=-1,ac=-1;
    private boolean climateSeen;
    private final int[] pressures={-1,-1,-1,-1};private final long[] times=new long[4];
    public MgHsCanReader(TelemetryStore store,long token,Listener listener){this.store=store;this.token=token;this.listener=listener;}
    public int profile(){return profile;}
    public boolean accept(int code,int value,long now){
        if(!store.owns(TelemetryStore.Source.CAN,token)||now<0||now>store.now()||!MgHsCanProfile.allows(code))return false;
        if(code==MgHsCanProfile.PROFILE){
            if(value<0)return false;
            if(profile==value)return true;
            store.setOnline(TelemetryStore.Source.CAN,false,token);profile=value;unit=-1;fan=-1;ac=-1;climateSeen=false;clearPressures();
            listener.profile(profile);store.setOnline(TelemetryStore.Source.CAN,MgHsCanProfile.matches(profile),token);return true;
        }
        if(!MgHsCanProfile.matches(profile))return false;
        if(MgHsCanProfile.supportsDoor(code)){listener.door(code,value==0||value==1?value:-1);return true;}
        if(code==MgHsCanProfile.PRESSURE_UNIT){
            if(value<0||value>2){unit=-1;clearPressures();return true;}
            if(unit>=0&&unit!=value)clearPressures();
            unit=value;for(int i=0;i<4;i++)publishPressure(i);return true;
        }
        if(code>=160&&code<=163){int index=code-160;pressures[index]=value;times[index]=now;publishPressure(index);return true;}
        if(code>=164&&code<=167){
            publish(MgHsCanProfile.TEMPERATURES[code-164],MgHsCanProfile.tireCelsius(value),now);
            return true;
        }
        if(code>=MgHsCanProfile.FIRST_TIRE_ALARM&&code<MgHsCanProfile.PRESSURE_UNIT){
            // The stock UI renders 1 as a warning. MainServer also initializes this slot to zero.
            publish(MgHsCanProfile.TIRE_ALARMS[code-MgHsCanProfile.FIRST_TIRE_ALARM],value==1?1.0:null,now);
            return true;
        }
        if(code==MgHsCanProfile.HVAC_LEFT||code==MgHsCanProfile.HVAC_RIGHT){
            Metric metric=code==MgHsCanProfile.HVAC_LEFT?Metric.HVAC_LEFT:Metric.HVAC_RIGHT;
            Double setpoint=MgHsCanProfile.climateSetpoint(value);
            publish(metric,setpoint,now);
            if(setpoint!=null&&!climateSeen){
                // The register snapshot for fan and A/C can be zero before the first climate frame.
                climateSeen=true;
                publishClimate(Metric.HVAC_FAN,fan,now);
                publishClimate(Metric.HVAC_AC,ac,now);
            }
            return true;
        }
        if(code==MgHsCanProfile.HVAC_FAN||code==MgHsCanProfile.HVAC_AC){
            if(code==MgHsCanProfile.HVAC_FAN){
                fan=value;
                if(climateSeen)publishClimate(Metric.HVAC_FAN,value,now);
            }else{
                ac=value;
                if(climateSeen)publishClimate(Metric.HVAC_AC,value,now);
            }
            return true;
        }
        return false;
    }
    private void publishClimate(Metric metric,int value,long now){
        publish(metric,metric.accepts(value)?(double)value:null,now);
    }
    private void publish(Metric metric,Double value,long time){
        if(value==null)store.invalidate(TelemetryStore.Source.CAN,metric,token);
        else store.putAt(TelemetryStore.Source.CAN,metric,value,time,token);
    }
    private void publishPressure(int index){
        publish(MgHsCanProfile.PRESSURES[index],MgHsCanProfile.tireKpa(pressures[index],unit),times[index]);
    }
    private void clearPressures(){Arrays.fill(pressures,-1);Arrays.fill(times,0);for(Metric metric:MgHsCanProfile.PRESSURES)store.invalidate(TelemetryStore.Source.CAN,metric,token);}
}
