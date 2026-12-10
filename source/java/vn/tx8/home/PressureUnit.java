package vn.tx8.home;

import java.util.Locale;

/** Display conversion only; telemetry remains in canonical kPa. */
public enum PressureUnit {
    KPA("kpa","kPa",1,0),BAR("bar","bar",.01,2),PSI("psi","psi",1/6.894757293168,1);
    public final String id,label;
    private final double factor;private final int decimals;
    PressureUnit(String id,String label,double factor,int decimals){this.id=id;this.label=label;this.factor=factor;this.decimals=decimals;}
    public static PressureUnit from(String id){for(PressureUnit unit:values())if(unit.id.equals(id))return unit;return KPA;}
    public String number(Double kPa){return kPa==null||!Double.isFinite(kPa)||kPa<0?"—":String.format(Locale.ROOT,"%."+decimals+"f",kPa*factor);}
    public String value(Double kPa){return number(kPa)+" "+label;}
}
