package vn.tx8.map.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RoutePlan {
    public final List<NavPoint> points;
    public final List<Step> steps;
    public final double meters,seconds,geometryMeters;
    public final double[] cumulative;
    public RoutePlan(List<NavPoint> points,List<Step> steps,double meters,double seconds){
        if(points==null||points.size()<2||points.size()>50000||!Double.isFinite(meters)||!Double.isFinite(seconds)
                ||meters<=0||seconds<=0)throw new IllegalArgumentException("Tuyến đường không hợp lệ");
        this.points=Collections.unmodifiableList(new ArrayList<>(points));
        this.steps=Collections.unmodifiableList(new ArrayList<>(steps));this.meters=meters;this.seconds=seconds;
        cumulative=new double[points.size()];
        for(int i=1;i<points.size();i++)cumulative[i]=cumulative[i-1]+NavPoint.distance(points.get(i-1),points.get(i));
        geometryMeters=cumulative[cumulative.length-1];
        if(geometryMeters<1||meters<geometryMeters*.5||meters>geometryMeters*3)
            throw new IllegalArgumentException("Hình học tuyến đường không nhất quán");
    }
    public static final class Step {
        public final String type,modifier,road,exitRef,directionSigns;
        public final int exit;
        public final double atMeters;
        public final NavPoint point;
        public final List<Integer> recommendedLanes;
        public final int laneCount;
        public Step(String type,String modifier,String road,int exit,double atMeters,NavPoint point){
            this(type,modifier,road,exit,atMeters,point,"","",0,Collections.emptyList());
        }
        public Step(String type,String modifier,String road,int exit,double atMeters,NavPoint point,
                    String exitRef,String directionSigns,int laneCount,List<Integer> recommendedLanes){
            this.type=type;this.modifier=modifier;this.road=road;this.exit=exit;this.atMeters=atMeters;this.point=point;
            this.exitRef=exitRef;this.directionSigns=directionSigns;this.laneCount=laneCount;
            this.recommendedLanes=Collections.unmodifiableList(new ArrayList<>(recommendedLanes));
        }
        public String instruction(){
            String action;
            if("arrive".equals(type))return "Đến điểm đích";
            if("depart".equals(type))action="Bắt đầu đi";
            else if(type.startsWith("exit "))action=exit>0?"Ra khỏi vòng xuyến ở lối "+exit:"Ra khỏi vòng xuyến";
            else if(type.contains("roundabout")||type.contains("rotary")||type.equals("roundabout turn"))action=exit>0?"Vào vòng xuyến, ra lối "+exit:"Đi qua vòng xuyến";
            else if("merge".equals(type))action="Nhập làn"+direction();
            else if(type.contains("ramp"))action="off ramp".equals(type)
                    ?(exitRef.isEmpty()?"Ra khỏi đường chính":"Ra lối "+exitRef)+direction():"Đi vào đường nhánh"+direction();
            else if("fork".equals(type))action="Giữ nhánh"+direction();
            else if("uturn".equals(modifier))action="Quay đầu";
            else if("left".equals(modifier))action="Rẽ trái";
            else if("right".equals(modifier))action="Rẽ phải";
            else if("slight left".equals(modifier))action="Chếch trái";
            else if("slight right".equals(modifier))action="Chếch phải";
            else if("sharp left".equals(modifier))action="Rẽ gắt sang trái";
            else if("sharp right".equals(modifier))action="Rẽ gắt sang phải";
            else action="Tiếp tục đi thẳng";
            String label=directionSigns.isEmpty()?road:directionSigns;
            return label==null||label.isEmpty()?action:action+" · "+label;
        }
        public String lanes(){
            if(recommendedLanes.isEmpty()||recommendedLanes.size()==laneCount)return "";
            StringBuilder text=new StringBuilder("Làn ");
            for(int i=0;i<recommendedLanes.size();i++){
                if(i>0)text.append(", ");
                text.append(recommendedLanes.get(i));
            }
            return text.append(" / ").append(laneCount).append(" (từ trái)").toString();
        }
        private String direction(){return modifier.contains("left")?" bên trái":modifier.contains("right")?" bên phải":"";}
        public String arrow(){return "arrive".equals(type)?"⚑":type.contains("roundabout")||type.contains("rotary")?"⟳":modifier.contains("uturn")?"↶":modifier.contains("left")?"↰":modifier.contains("right")?"↱":"↑";}
    }
}
