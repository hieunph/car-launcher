package vn.tx8.vehicle.core;

import java.util.Locale;
import java.util.Set;

/** Value, availability and the hardware required to read it are always shown separately. */
public final class MetricReadout {
    public enum State {READY, DISABLED, EXPIRED, CAN_UNMAPPED, OBD_UNSUPPORTED, WAITING_CAN, WAITING_OBD, WAITING_VALUE}
    public final Metric metric;public final TelemetryStore.Snapshot snapshot;public final State state;
    private MetricReadout(Metric metric,TelemetryStore.Snapshot snapshot,State state){this.metric=metric;this.snapshot=snapshot;this.state=state;}
    public static MetricReadout of(Metric metric,String mode,TelemetryStore.Snapshot snapshot,boolean canMapped,Set<Metric> obdSupported){
        State state;boolean canOnly=MgHsCanProfile.supports(metric);
        if(snapshot.availability==TelemetryStore.Availability.DISABLED)state=State.DISABLED;
        else if(snapshot.reading!=null)state=State.READY;
        else if("can".equals(mode)&&!canMapped)state=State.CAN_UNMAPPED;
        else if("obd".equals(mode)&&canOnly)state=State.OBD_UNSUPPORTED;
        else if(snapshot.availability==TelemetryStore.Availability.EXPIRED)state=State.EXPIRED;
        else if(!"can".equals(mode)&&snapshot.obdOnline&&!canOnly&&metric!=Metric.ADAPTER_VOLTAGE&&!obdSupported.contains(metric)&&(!canMapped||"obd".equals(mode)))state=State.OBD_UNSUPPORTED;
        else if("obd".equals(mode)||!canMapped)state=snapshot.obdOnline?State.WAITING_VALUE:State.WAITING_OBD;
        else state=snapshot.canOnline?State.WAITING_VALUE:State.WAITING_CAN;
        return new MetricReadout(metric,snapshot,state);
    }
    public String number(boolean detailed){if(state!=State.READY)return "—";boolean voltage=metric==Metric.VOLTAGE||metric==Metric.ADAPTER_VOLTAGE;return String.format(Locale.ROOT,voltage?(detailed?"%.2f":"%.1f"):"%.0f",snapshot.reading.value);}
    public String value(){
        if(state!=State.READY)return "—";
        if(MgHsCanProfile.isClimateSetpoint(metric)){
            if(snapshot.reading.value==-2)return "LO";
            if(snapshot.reading.value==-3)return "HI";
        }
        return number(true)+" "+metric.unit;
    }
    public String requiredSource(){return MgHsCanProfile.supports(metric)?"CAN":"ELM327";}
    private String actualSource(){return snapshot.reading!=null&&snapshot.reading.source==TelemetryStore.Source.CAN?"CAN":"ELM327";}
    public String compact(){
        String source=state==State.READY?actualSource():requiredSource();
        if(state==State.READY)return metric.unit+" · "+source;
        if(state==State.DISABLED)return metric.unit+" · "+source+" tắt";
        if(state==State.EXPIRED)return metric.unit+" · "+source+" hết hạn";
        if(state==State.OBD_UNSUPPORTED)return metric.unit+" · "+(MgHsCanProfile.supports(metric)?"Cần CAN":"ECU không hỗ trợ");
        return metric.unit+" · Cần "+source;
    }
    public String detail(){
        String needed=requiredSource();
        switch(state){
            case READY:return actualSource()+" · nhận "+Math.max(0,(snapshot.observedAt-snapshot.reading.time)/1000)+" giây trước";
            case DISABLED:return needed+" · nguồn xe đang tắt";
            case EXPIRED:return needed+" · dữ liệu hết hạn, chờ bản tin mới";
            case CAN_UNMAPPED:return "Cần ELM327 · chưa xác nhận mã CAN cho thông số này";
            case OBD_UNSUPPORTED:return MgHsCanProfile.supports(metric)?"Cần CAN · ELM327 chuẩn không đọc trường này":"ELM327 · ECU không công bố PID này";
            case WAITING_CAN:return "CAN · chờ profile MG HS RZC và bản tin";
            case WAITING_OBD:return "Cần ELM327 · "+ElmProtocol.pidLabel(metric);
            default:return needed+" · đã kết nối, chờ số đo";
        }
    }
}
