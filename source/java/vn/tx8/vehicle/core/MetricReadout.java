package vn.tx8.vehicle.core;

import java.util.Locale;
import java.util.Set;

/** Presentation of one atomic selection; capability labels never fabricate measurements. */
public final class MetricReadout {
    public enum State {READY, DISABLED, EXPIRED, CAN_UNMAPPED, OBD_UNSUPPORTED, WAITING_CAN, WAITING_OBD, WAITING_VALUE}
    public final Metric metric;public final TelemetryStore.Snapshot snapshot;public final State state;
    private MetricReadout(Metric metric,TelemetryStore.Snapshot snapshot,State state){this.metric=metric;this.snapshot=snapshot;this.state=state;}
    public static MetricReadout of(Metric metric,String mode,TelemetryStore.Snapshot snapshot,boolean canMapped,Set<Metric> obdSupported){
        State state;boolean tire=metric.name().startsWith("TIRE_");
        if(snapshot.availability==TelemetryStore.Availability.DISABLED)state=State.DISABLED;
        else if(snapshot.reading!=null)state=State.READY;
        else if("can".equals(mode)&&!canMapped)state=State.CAN_UNMAPPED;
        else if("obd".equals(mode)&&tire)state=State.OBD_UNSUPPORTED;
        else if(snapshot.availability==TelemetryStore.Availability.EXPIRED)state=State.EXPIRED;
        else if(!"can".equals(mode)&&snapshot.obdOnline&&!tire&&metric!=Metric.ADAPTER_VOLTAGE&&!obdSupported.contains(metric)&&(!canMapped||"obd".equals(mode)))state=State.OBD_UNSUPPORTED;
        else if("obd".equals(mode)||!canMapped)state=snapshot.obdOnline?State.WAITING_VALUE:State.WAITING_OBD;
        else state=snapshot.canOnline?State.WAITING_VALUE:State.WAITING_CAN;
        return new MetricReadout(metric,snapshot,state);
    }
    public String number(boolean detailed){if(state!=State.READY)return "—";boolean voltage=metric==Metric.VOLTAGE||metric==Metric.ADAPTER_VOLTAGE;return String.format(Locale.ROOT,voltage?(detailed?"%.2f":"%.1f"):"%.0f",snapshot.reading.value);}
    public String value(){return state==State.READY?number(true)+" "+metric.unit:"—";}
    public String compact(){
        String status;
        switch(state){
            case READY:status=snapshot.reading.source.name();break;
            case DISABLED:status="Tắt";break;
            case EXPIRED:status="Hết hạn";break;
            case CAN_UNMAPPED:status="Chưa hỗ trợ";break;
            case OBD_UNSUPPORTED:status="Không PID";break;
            case WAITING_CAN:status="Chờ CAN";break;
            case WAITING_OBD:status="Chờ ELM";break;
            default:status="Đang chờ";
        }
        return metric.unit+" · "+status;
    }
    public String detail(){
        switch(state){
            case READY:return snapshot.reading.source.name()+" · nhận "+Math.max(0,(snapshot.observedAt-snapshot.reading.time)/1000)+" giây trước";
            case DISABLED:return "Đã tắt nguồn thông tin xe";
            case EXPIRED:return "Dữ liệu quá hạn · chờ số đo mới";
            case CAN_UNMAPPED:return "Bộ đọc CAN chưa hỗ trợ thông số này";
            case OBD_UNSUPPORTED:return metric.name().startsWith("TIRE_")?"ELM327 chuẩn chưa hỗ trợ TPMS":"ECU không công bố PID này";
            case WAITING_CAN:return "Chờ nguồn CAN đúng profile";
            case WAITING_OBD:return "Kết nối ELM327 để đọc thông số";
            default:return "Nguồn đã kết nối · chờ số đo";
        }
    }
}
