package vn.tx8.map.core;

/** OSM observation. Missing fee/opening/access data stays unknown. */
public final class Poi {
    public final String id,category,opening,fee,access;
    public final NavPoint point;
    public final double distance,ahead;
    public final boolean areaCenter;
    public Poi(String id,String category,NavPoint point,String opening,String fee,String access,PoiArea.Hit hit,boolean center){
        this.id=id;this.category=category;this.point=point;this.opening=opening;this.fee=fee;this.access=access;distance=hit.distance;ahead=hit.ahead;areaCenter=center;
    }
    public String type(){return category.equals("fuel")?"Cây xăng":"Bãi đỗ";}
    public String details(){
        String text=type()+" · "+(category.equals("fuel")?"Chưa có giá nhiên liệu":fee.equals("yes")?"Có phí theo OSM":fee.equals("no")?"Không phí theo OSM":"Chưa rõ phí");
        text+="\n"+(access.equals("customers")?"Dành cho khách hàng":access.equals("destination")?"Có điều kiện tiếp cận":access.equals("yes")||access.equals("permissive")?"Cho phép tiếp cận theo OSM":"Quyền vào chưa rõ");
        if(!opening.isEmpty())text+="\nGiờ ghi trong OSM: "+opening;
        return text+"\nChưa có tình trạng mở cửa/chỗ trống trực tiếp."+(areaCenter?"\nTọa độ là tâm khu vực, có thể chưa phải cổng vào.":"");
    }
}
