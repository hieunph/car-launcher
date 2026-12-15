package vn.tx8.vehicle.core;

public enum Metric {
    SPEED("Tốc độ xe","km/h",0,350,4000), RPM("Vòng tua động cơ","v/ph",0,16384,4000),
    COOLANT("Nhiệt độ nước làm mát","°C",-40,215,15000), VOLTAGE("Điện áp ECU","V",0,65.535,15000),
    ADAPTER_VOLTAGE("Điện áp tại cổng OBD","V",0,40,15000), FUEL("Mức nhiên liệu","%",0,100,60000),
    LOAD("Tải động cơ","%",0,100,10000), INTAKE("Nhiệt độ khí nạp","°C",-40,215,15000),
    THROTTLE("Bướm ga","%",0,100,10000),
    TIRE_FL("Lốp trước trái","kPa",0,1500,120000), TIRE_FR("Lốp trước phải","kPa",0,1500,120000),
    TIRE_RL("Lốp sau trái","kPa",0,1500,120000), TIRE_RR("Lốp sau phải","kPa",0,1500,120000), TIRE_TEMP_FL("Nhiệt độ lốp trước trái","°C",-60,194,120000), TIRE_TEMP_FR("Nhiệt độ lốp trước phải","°C",-60,194,120000), TIRE_TEMP_RL("Nhiệt độ lốp sau trái","°C",-60,194,120000), TIRE_TEMP_RR("Nhiệt độ lốp sau phải","°C",-60,194,120000);
    public final String title,unit; public final double min,max; public final long ttl;
    Metric(String title,String unit,double min,double max,long ttl){this.title=title;this.unit=unit;this.min=min;this.max=max;this.ttl=ttl;}
    public boolean accepts(double value){return Double.isFinite(value)&&value>=min&&value<=max;}
}
