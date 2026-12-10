package vn.tx8.wyn;

import java.util.Arrays;

public final class WynCoreTest {
    private static int checks;
    private static void check(boolean result,String name){checks++;if(!result)throw new AssertionError(name);}
    private static WynReading parse(String... values){return WynUiParser.parse(Arrays.asList(values),1000);}
    public static void main(String[] args){
        WynReading reading=parse("Giới hạn tốc độ: 50 km/h","Tốc độ: 55 km/h","Khoảng cách: 250 m","Biển báo tiếp theo: Camera giao thông");
        check(reading!=null&&reading.limitKmh==50,"explicit limit");check(reading.speedKmh==55,"explicit speed");check(reading.distanceMeters==250,"distance");check(reading.overspeed(),"overspeed");check(reading.nextSign.equals("Camera giao thông"),"next sign");
        reading=parse("Giới hạn tốc độ","60","Tốc độ hiện tại","0 km/h");check(reading!=null&&reading.speedKmh==0&&reading.limitKmh==60,"label-value siblings, zero speed");
        reading=parse("Speed limit: 80 km/h","Current speed: 70 km/h","Distance: 1.5 km");check(reading!=null&&reading.distanceMeters==1500&&!reading.overspeed(),"English/km");
        reading=parse("Giới hạn tốc độ: 50","Tốc độ: 40","Biển báo tiếp theo: Giới hạn tốc độ 60");check(reading!=null&&reading.limitKmh==50,"next sign is not current limit");
        check(parse("50","0","250 m")==null,"never guess bare numbers");
        check(parse("Tốc độ: 55")==null,"limit required");check(parse("Giới hạn tốc độ: 50")==null,"speed required");
        check(parse("Giới hạn tốc độ: 0","Tốc độ: 0")==null,"zero limit unknown");
        check(parse("Giới hạn tốc độ: -50","Tốc độ: 0")==null,"negative limit");
        check(parse("Giới hạn tốc độ: 999","Tốc độ: 0")==null,"out of range limit");
        check(parse("Giới hạn tốc độ: 53","Tốc độ: 0")==null,"nonstandard limit");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 999")==null,"out of range speed");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 10","Giới hạn tốc độ: 60")==null,"ambiguous limit");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 10","Tốc độ: 20")==null,"ambiguous speed");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 0","Mất tín hiệu GPS")==null,"GPS loss clears data");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 0","Chưa có vị trí")==null,"unknown location");
        check(parse("Giới hạn tốc độ: 50","Tốc độ: 0","Khoảng cách: 999 km")==null,"invalid distance");
        check(WynUiParser.parse(null,1000)==null,"missing tree");
        reading=WynUiParser.parse(Arrays.asList("0\nkm/h\n50","Bấm [Điều chỉnh] > [Ủng hộ] để bỏ quảng cáo_"),1000,true);
        check(reading!=null&&reading.speedKmh==0&&reading.limitKmh==50,"observed official 240 merged bubble, ad ignored");
        reading=WynUiParser.parse(Arrays.asList("65\nkm/h\n50"),1000,true);
        check(reading!=null&&reading.speedKmh==65&&reading.limitKmh==50&&reading.overspeed(),"merged speed before limit");
        check(parse("0\nkm/h\n50")==null,"merged format requires known WYN version");
        check(WynUiParser.parse(Arrays.asList("0","km/h","50"),1000,true)==null,"unrelated nodes not merged");
        check(WynUiParser.parse(Arrays.asList("0\nkm/h\n50\n60"),1000,true)==null,"unknown merged layout rejected");
        check(WynUiParser.parse(Arrays.asList("Sale 0\nkm/h\n50"),1000,true)==null,"prefix text rejected");
        check(WynUiParser.parse(Arrays.asList("0\nkm/h\n0"),1000,true)==null,"merged zero limit rejected");
        check(WynUiParser.parse(Arrays.asList("0\nkm/h\n50","Tốc độ: 10"),1000,true)==null,"merged conflict rejected");
        check(WynUiParser.parse(Arrays.asList("0\nkm/h\n50","Mất tín hiệu GPS"),1000,true)==null,"merged GPS unavailable");
        final long[] now={1000};WynStore store=new WynStore(()->now[0]);long first=store.begin();
        store.accept(first,new WynReading(50,0,null,"",1000));check(store.get()!=null,"fresh reading");
        now[0]=6001;check(store.get()==null,"stale clears");
        now[0]=1000;store.accept(first,new WynReading(50,0,null,"",1001));check(store.get()==null,"future observation rejected");
        store.accept(first,new WynReading(50,0,null,"",1000));store.clear();check(store.get()==null,"user disable clears");
        long second=store.begin();store.accept(second,new WynReading(80,20,null,"",1000));store.accept(first,new WynReading(50,0,null,"",1000));check(store.get().limitKmh==80,"old reader cannot overwrite");
        store.end(first);check(store.get()!=null,"old reader cannot stop new reader");store.clear(first);check(store.get()!=null,"old reader cannot clear new reader");
        store.end(second);check(store.get()==null,"disconnect clears");
        store.accept(second,new WynReading(80,20,null,"",1000));check(store.get()==null,"ended session cannot restore data");
        long third=store.begin();store.accept(third,new WynReading(50,0,null,"",1000));store.accept(third,null);check(store.get()==null,"unreadable layout clears");
        System.out.println("PASS "+checks+" WYN parsing, ambiguity, freshness and session checks (fixtures).");
    }
}
