package vn.tx8.vehicle.core;

/** Interoperability facts from the FYT RZC MG HS callback, not guessed engine IDs. */
public final class MgHsCanProfile {
    public static boolean matches(int id){return id==852241||id==1048849;}
    public static final int[] CODES={0,1,2,3,4,5,160,161,162,163,172};
    public static boolean supports(Metric metric){return metric==Metric.TIRE_FL||metric==Metric.TIRE_FR||metric==Metric.TIRE_RL||metric==Metric.TIRE_RR;}
    private MgHsCanProfile(){}
    public static Double tireKpa(int raw,int unit){
        if(raw<=0||raw==255||raw==65535)return null;
        double value;if(unit==0)value=raw*10.0;else if(unit==1)value=raw*10.0;else if(unit==2)value=raw*6.894757293;else return null;
        return Metric.TIRE_FL.accepts(value)?value:null;
    }
}
