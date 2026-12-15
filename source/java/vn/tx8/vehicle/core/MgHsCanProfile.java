package vn.tx8.vehicle.core;

/** Confirmed in TX8 MainServer 26.0817 and CAN UI 2126111214. Read subscriptions only. */
public final class MgHsCanProfile {
    public static final int MODULE=7, PROFILE=1000, PRESSURE_UNIT=172;
    public static final int[] CODES={1,2,3,4,5,160,161,162,163,164,165,166,167,172};
    public static final Metric[] PRESSURES={Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR};
    public static final Metric[] TEMPERATURES={Metric.TIRE_TEMP_FL,Metric.TIRE_TEMP_FR,Metric.TIRE_TEMP_RL,Metric.TIRE_TEMP_RR};
    private MgHsCanProfile(){}
    public static boolean matches(int id){return id==852241||id==1048849;}
    public static String label(int id){return id==852241?"MG HS 2019 · RZC":id==1048849?"MG HS 2019 HIGH/360 · RZC":"Profile chưa hỗ trợ · "+id;}
    public static boolean allows(int code){if(code==PROFILE)return true;for(int allowed:CODES)if(code==allowed)return true;return false;}
    public static boolean isPressure(Metric metric){for(Metric value:PRESSURES)if(value==metric)return true;return false;}
    public static boolean supports(Metric metric){if(isPressure(metric))return true;for(Metric value:TEMPERATURES)if(value==metric)return true;return false;}
    public static boolean supportsDoor(int index){return index>=1&&index<=5;}
    public static Double tireKpa(int raw,int unit){
        // 255 is unavailable in the firmware. Zero must remain a possible reported pressure.
        if(raw<0||raw>=255)return null;
        double value;if(unit==0||unit==1)value=raw*10.0;else if(unit==2)value=raw*6.894757293;else return null;
        return Metric.TIRE_FL.accepts(value)?value:null;
    }
    public static Double tireCelsius(int raw){return raw>=0&&raw<255?raw-60.0:null;}
}
