package vn.tx8.map;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.TextView;
import android.widget.Toast;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.offline.OfflineManager;
import org.maplibre.android.offline.OfflineRegion;
import org.maplibre.android.offline.OfflineRegionError;
import org.maplibre.android.offline.OfflineRegionStatus;
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition;
import vn.tx8.map.core.NavPoint;
import vn.tx8.map.core.RoutePlan;

final class OfflineMaps {
    private static final int MIN_ZOOM = 8, MAX_ZOOM = 14;
    private static final int ESTIMATED_TILE_LIMIT = 900;
    private static final long DOWNLOAD_TILE_LIMIT = 2800, DOWNLOAD_BYTE_LIMIT = 42_000_000L;
    private final Activity activity;
    private final NativeMapPane host;
    private final OfflineManager manager;
    private OfflineRegion active;
    private AlertDialog dialog;
    private boolean opening, destroyed;
    private int session;

    OfflineMaps(Activity activity, NativeMapPane host) {
        this.activity=activity;
        this.host=host;
        manager=OfflineManager.getInstance(activity.getApplicationContext());
    }

    void show(RoutePlan route) {
        dialog=new AlertDialog.Builder(activity).setTitle("Bản đồ ngoại tuyến")
                .setItems(new String[]{"Tải quanh tâm bản đồ (khoảng 8 × 8 km)","Tải vùng bao tuyến đang xem","Các vùng đã lưu"},(d,index)->{
                    if(index==2){list();return;}
                    if(index==1&&route==null){toast("Tính tuyến trước khi tải bản đồ dọc tuyến");return;}
                    create(index==1?route:null);
                }).setNegativeButton("Đóng",null).show();
    }

    private void create(RoutePlan route) {
        if(opening||active!=null)return;
        if(!MapNetwork.online(activity)){toast("Kết nối Internet để tải bản đồ");return;}
        final OfflineTilePyramidRegionDefinition definition;
        try{definition=definition(route,host.mapCenter(),host.basemapStyle(host.isLightMap()),activity.getResources().getDisplayMetrics().density);}
        catch(IllegalArgumentException error){toast(error.getMessage());return;}
        String text=(route==null?host.mapCenter().coordinates():"Vùng bao tuyến")+" · "+(host.isLightMap()?"Sáng":"Tối");
        dialog=new AlertDialog.Builder(activity).setTitle("Tải bản đồ ngoại tuyến")
                .setMessage(text+"\nMức chi tiết "+(int)definition.getMaxZoom()+" · OpenFreeMap / OpenStreetMap\n\nBản đồ và tuyến đã tính vẫn xem được khi mất mạng. Tìm địa chỉ mới và tính lại tuyến cần Internet.")
                .setPositiveButton("Tải",(d,w)->startNew(definition,text)).setNegativeButton("Hủy",null).show();
    }

    static OfflineTilePyramidRegionDefinition definition(RoutePlan route,NavPoint center,String style,float density){
        double north=center.latitude,south=center.latitude,east=center.longitude,west=center.longitude;
        if(route!=null){
            NavPoint first=route.points.get(0);north=south=first.latitude;east=west=first.longitude;
            for(NavPoint p:route.points){north=Math.max(north,p.latitude);south=Math.min(south,p.latitude);east=Math.max(east,p.longitude);west=Math.min(west,p.longitude);}
        }
        double pad=route==null?.036:.009;
        double longitudePad=pad/Math.max(.12,Math.cos(Math.toRadians((north+south)/2)));
        north=Math.min(85,north+pad);south=Math.max(-85,south-pad);east=Math.min(180,east+longitudePad);west=Math.max(-180,west-longitudePad);
        if(north<=south||east<=west||east-west>=180)throw new IllegalArgumentException("Vùng quá rộng. Thu nhỏ phạm vi tải.");
        LatLngBounds area=LatLngBounds.from(north,east,south,west);
        for(int zoom=MAX_ZOOM;zoom>=12;zoom--){
            if(tiles(area,zoom)<=ESTIMATED_TILE_LIMIT)return new OfflineTilePyramidRegionDefinition(style,area,MIN_ZOOM,zoom,density,false);
        }
        throw new IllegalArgumentException("Tuyến quá dài cho một lượt tải. Tải từng vùng quanh những đoạn cần dùng.");
    }

    private static long tiles(LatLngBounds area,int max) {
        long total=0;
        for(int z=MIN_ZOOM;z<=max;z++){
            int scale=1<<z;
            long width=tileX(area.getLonEast(),scale)-tileX(area.getLonWest(),scale)+1;
            long height=tileY(area.getLatSouth(),scale)-tileY(area.getLatNorth(),scale)+1;
            total+=width*height;
        }
        return total;
    }

    private static int tileX(double lon,int scale){return Math.min(scale-1,(int)Math.floor((lon+180)/360*scale));}
    private static int tileY(double lat,int scale){
        double s=Math.sin(Math.toRadians(lat));
        return (int)Math.floor((.5-Math.log((1+s)/(1-s))/(4*Math.PI))*scale);
    }

    private void startNew(OfflineTilePyramidRegionDefinition definition,String label){
        if(opening||active!=null||destroyed)return;
        opening=true;
        int token=++session;
        byte[] metadata=(label+" · "+DateFormat.getDateInstance(DateFormat.SHORT,new Locale("vi","VN")).format(new Date())).getBytes(StandardCharsets.UTF_8);
        manager.createOfflineRegion(definition,metadata,new OfflineManager.CreateOfflineRegionCallback(){
            @Override public void onCreate(OfflineRegion region){if(token!=session||destroyed)return;opening=false;download(region,0);}
            @Override public void onError(String error){if(token==session&&!destroyed){opening=false;toast("Chưa tạo được vùng ngoại tuyến");}}
        });
    }

    private void download(OfflineRegion region,long bytes){
        if(active!=null||destroyed)return;
        if(!MapNetwork.online(activity)){toast("Kết nối Internet để tiếp tục tải");return;}
        if(bytes>=DOWNLOAD_BYTE_LIMIT){toast("Vùng đã chạm giới hạn dung lượng. Chọn vùng nhỏ hơn.");return;}
        active=region;
        TextView progress=new TextView(activity);
        int inset=(int)(24*activity.getResources().getDisplayMetrics().density);
        progress.setPadding(inset,inset,inset,inset);progress.setText("Đang chuẩn bị tải…");
        AlertDialog panel=new AlertDialog.Builder(activity).setTitle("Đang tải bản đồ").setView(progress).setNegativeButton("Tạm dừng",null).create();
        dialog=panel;
        panel.setOnDismissListener(d->{if(active==region)stopDownload();});
        panel.show();
        region.setObserver(new OfflineRegion.OfflineRegionObserver(){
            @Override public void onStatusChanged(OfflineRegionStatus status){
                if(active!=region)return;
                if(status.isComplete()){finish(region,panel,"Đã lưu vùng bản đồ");return;}
                if(status.getCompletedResourceSize()>=DOWNLOAD_BYTE_LIMIT||status.getCompletedTileCount()>=DOWNLOAD_TILE_LIMIT){
                    finish(region,panel,"Vùng đã chạm giới hạn tải. Chọn vùng nhỏ hơn.");return;
                }
                if(!MapNetwork.online(activity)){finish(region,panel,"Mất mạng. Có thể tải tiếp trong Các vùng đã lưu.");return;}
                progress.setText(progress(status));
            }
            @Override public void onError(OfflineRegionError error){finish(region,panel,"Tạm dừng tải. Kiểm tra Internet và tiếp tục trong Các vùng đã lưu.");}
            @Override public void mapboxTileCountLimitExceeded(long limit){finish(region,panel,"Đã chạm giới hạn số ô bản đồ");}
        });
        MapNetwork.startDownload(bytes);
        region.setDownloadState(OfflineRegion.STATE_ACTIVE);
    }

    private void finish(OfflineRegion region,AlertDialog panel,String message){
        if(active!=region)return;
        stopDownload();panel.dismiss();toast(message);
    }

    private void stopDownload(){
        OfflineRegion region=active;
        if(region==null)return;
        active=null;
        region.setDownloadState(OfflineRegion.STATE_INACTIVE);
        region.setObserver(null);
        MapNetwork.stopDownload();
    }

    private void list(){
        int token=session;
        manager.listOfflineRegions(new OfflineManager.ListOfflineRegionsCallback(){
            @Override public void onList(OfflineRegion[] regions){
                if(token!=session||destroyed)return;
                if(regions==null||regions.length==0){toast("Chưa có vùng bản đồ tải trước");return;}
                String[] items=new String[regions.length];for(int i=0;i<items.length;i++)items[i]=name(regions[i]);
                dialog=new AlertDialog.Builder(activity).setTitle("Vùng bản đồ đã lưu").setItems(items,(d,i)->inspect(regions[i]))
                        .setNegativeButton("Đóng",null).show();
            }
            @Override public void onError(String error){if(!destroyed)toast("Chưa đọc được vùng ngoại tuyến");}
        });
    }

    private void inspect(OfflineRegion region){
        int token=session;
        region.getStatus(new OfflineRegion.OfflineRegionStatusCallback(){
            @Override public void onStatus(OfflineRegionStatus status){
                if(token!=session||destroyed)return;
                AlertDialog.Builder edit=new AlertDialog.Builder(activity).setTitle(name(region))
                        .setMessage((status.isComplete()?"Sẵn sàng ngoại tuyến\n":"Đang tải dở\n")+progress(status))
                        .setNegativeButton("Đóng",null).setNeutralButton("Xóa vùng",(d,w)->confirmDelete(region));
                if(status.isComplete())edit.setPositiveButton("Xem vùng",(d,w)->{
                    if(region.getDefinition() instanceof OfflineTilePyramidRegionDefinition){
                        OfflineTilePyramidRegionDefinition def=(OfflineTilePyramidRegionDefinition)region.getDefinition();
                        host.openOfflineArea(def.getBounds(),def.getStyleURL().endsWith("/liberty"),def.getMaxZoom());
                    }
                });
                else edit.setPositiveButton("Tải tiếp",(d,w)->download(region,status.getCompletedResourceSize()));
                dialog=edit.show();
            }
            @Override public void onError(String error){if(!destroyed)toast("Chưa đọc được vùng ngoại tuyến");}
        });
    }

    private void confirmDelete(OfflineRegion region){
        dialog=new AlertDialog.Builder(activity).setTitle("Xóa vùng bản đồ đã tải?").setMessage(name(region))
                .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->region.delete(new OfflineRegion.OfflineRegionDeleteCallback(){
                    @Override public void onDelete(){if(!destroyed)list();}
                    @Override public void onError(String error){if(!destroyed)toast("Chưa xóa được vùng bản đồ");}
                })).show();
    }

    private static String progress(OfflineRegionStatus status){
        return String.format(new Locale("vi","VN"),"%d ô · %.1f MB",status.getCompletedTileCount(),status.getCompletedResourceSize()/1_000_000.0);
    }
    private static String name(OfflineRegion region){String value=new String(region.getMetadata(),StandardCharsets.UTF_8);return value.isEmpty()?"Vùng bản đồ":value;}
    private void toast(String message){Toast.makeText(activity,message,Toast.LENGTH_LONG).show();}
    void pause(){session++;opening=false;stopDownload();if(dialog!=null)dialog.dismiss();}
    void destroy(){pause();destroyed=true;}
}
