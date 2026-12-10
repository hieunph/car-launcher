package vn.tx8.wyn;

/** One coherent observation of WYN's published on-screen warning, never vehicle CAN data. */
public final class WynReading {
    public final Integer limitKmh, speedKmh, distanceMeters;
    public final String nextSign;
    public final long observedAt;
    public WynReading(Integer limitKmh,Integer speedKmh,Integer distanceMeters,String nextSign,long observedAt){
        if(limitKmh!=null&&(limitKmh<5||limitKmh>150||limitKmh%5!=0))throw new IllegalArgumentException("Invalid speed limit");
        if(speedKmh!=null&&(speedKmh<0||speedKmh>300))throw new IllegalArgumentException("Invalid speed");
        if(distanceMeters!=null&&(distanceMeters<0||distanceMeters>50000))throw new IllegalArgumentException("Invalid distance");
        if(nextSign==null||nextSign.length()>80||observedAt<0)throw new IllegalArgumentException("Invalid observation");
        this.limitKmh=limitKmh;this.speedKmh=speedKmh;this.distanceMeters=distanceMeters;this.nextSign=nextSign;this.observedAt=observedAt;
    }
    public boolean overspeed(){return limitKmh!=null&&speedKmh!=null&&speedKmh>limitKmh;}
}
