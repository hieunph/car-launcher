package vn.tx8.embed;

import android.app.Activity;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.IBinder;
import android.os.Parcel;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** An actual native application surface, including that application's own search UI. */
public final class EmbeddedMapView extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final Activity activity;
    private final TextureView texture;
    private final TextView state;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private VirtualDisplay display;
    private Surface surface;
    private SurfaceTexture retained;
    private volatile String selectedPackage;
    private volatile boolean connected, destroyed;
    private volatile int displayId=-1, generation;
    private volatile String lastError="";
    private final Runnable bridgeChanged=()->{
        connected=false;
        if(BridgeConnection.service!=null)connect();else message("Chưa kết nối ứng dụng");
    };

    public EmbeddedMapView(Activity activity,String target) {
        super(activity);this.activity=activity;selectedPackage=target;
        texture=new TextureView(activity);texture.setSurfaceTextureListener(this);texture.setFocusableInTouchMode(true);
        addView(texture,new LayoutParams(-1,-1));
        state=new TextView(activity);state.setGravity(Gravity.CENTER);state.setTextSize(16);state.setLineSpacing(12,1);state.setPadding(32,32,32,32);state.setOnClickListener(v->{if(!connected&&!destroyed)connect();});
        addView(state,new LayoutParams(-1,-1));message("Đang kết nối ứng dụng…");
        texture.setOnTouchListener((view,event)->{
            if(!connected||destroyed)return true;
            texture.requestFocus();MotionEvent copy=localEvent(event);final int id=displayId, version=generation;
            worker.execute(()->{try{if(version==generation&&connected)transact(3,id,null,copy);}catch(Exception error){failure(error,version);}finally{copy.recycle();}});
            return true;
        });
        BridgeConnection.listeners.add(bridgeChanged);
    }
    public String appName(){switch(selectedPackage){case "com.waze":return "Waze";case "com.google.android.youtube":return "YouTube";case "com.google.android.apps.youtube.music":return "YouTube Music";default:return "Google Maps";}}
    public String packageName(){return selectedPackage;}
    public void selectPackage(String target){
        if(!target.equals("com.waze")&&!target.equals("com.google.android.apps.maps")&&!target.equals("com.google.android.youtube")&&!target.equals("com.google.android.apps.youtube.music"))throw new IllegalArgumentException("Unsupported map app");
        if(target.equals(selectedPackage))return;
        selectedPackage=target;generation++;connected=false;connect();
    }
    private MotionEvent localEvent(MotionEvent event){
        int count=event.getPointerCount();MotionEvent.PointerProperties[] properties=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coordinates=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){properties[i]=new MotionEvent.PointerProperties();coordinates[i]=new MotionEvent.PointerCoords();event.getPointerProperties(i,properties[i]);event.getPointerCoords(i,coordinates[i]);}
        return MotionEvent.obtain(event.getDownTime(),event.getEventTime(),event.getAction(),count,properties,coordinates,event.getMetaState(),event.getButtonState(),event.getXPrecision(),event.getYPrecision(),0,event.getEdgeFlags(),InputDevice.SOURCE_TOUCHSCREEN,event.getFlags());
    }
    private void message(String text){post(()->{if(!destroyed){boolean retry=text.startsWith("Chưa");state.setText(retry?"Ứng dụng chưa sẵn sàng\n\nChạm để kết nối lại":text);state.setContentDescription(appName()+". "+state.getText());state.setClickable(retry);state.setVisibility(text.isEmpty()?GONE:VISIBLE);}});}
    private String transact(int command,int id,String target,MotionEvent event)throws Exception{
        IBinder binder=BridgeConnection.service;if(binder==null||!binder.isBinderAlive())throw new IllegalStateException("ADB companion chưa chạy");
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        try{
            data.writeInterfaceToken("vn.tx8.home.NavigationBridge.v4");
            if(command!=1)data.writeInt(id);if(command==2)data.writeString(target);if(event!=null)event.writeToParcel(data,0);
            if(!binder.transact(command,data,reply,0))throw new IllegalStateException("Companion chưa được cập nhật");
            reply.readException();return reply.readString();
        }finally{data.recycle();reply.recycle();}
    }
    public void connect(){
        if(destroyed)return;
        final String target=selectedPackage;final int id=displayId, version=generation;
        if(activity.getPackageManager().getLaunchIntentForPackage(target)==null){connected=false;lastError="Chưa cài "+appName();message(lastError);return;}
        if(id<=0)return;
        message("Đang mở "+appName()+"…");
        worker.execute(()->{try{
            if(version!=generation||destroyed)return;
            if(!"4".equals(transact(1,0,null,null)))throw new IllegalStateException("Cần companion phiên bản 0.7.2");
            String result=transact(2,id,target,null);
            if(version!=generation||destroyed)return;
            connected=true;lastError="";message("");android.util.Log.i("MGNavigation","READY display="+id+" app="+target+" "+result);
        }catch(Exception error){failure(error,version);}});
    }
    private void failure(Exception error,int version){
        if(version!=generation||destroyed)return;
        connected=false;lastError=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();message("Chưa kết nối "+appName());
        android.util.Log.w("MGNavigation",error.toString());
    }
    public void resume(){if(!connected)connect();}
    public void focusMap(){if(connected)texture.requestFocus();else connect();}
    public void back(){if(connected&&!destroyed){final int id=displayId,version=generation;worker.execute(()->{try{if(version==generation)transact(4,id,null,null);}catch(Exception error){failure(error,version);}});}}
    public String status(){return connected?appName()+" · Đang chạy trong Home":lastError.isEmpty()?"Chưa kết nối companion":lastError;}
    public void setColors(int background,int foreground){setBackgroundColor(background);state.setBackgroundColor(background);state.setTextColor(foreground);}
    @Override public void onSurfaceTextureAvailable(SurfaceTexture value,int width,int height){
        if(display!=null){if(retained!=null&&retained!=value){texture.setSurfaceTexture(retained);value.release();}display.resize(Math.max(1,width),Math.max(1,height),getResources().getDisplayMetrics().densityDpi);return;}
        retained=value;surface=new Surface(value);
        DisplayManager manager=(DisplayManager)activity.getSystemService(Context.DISPLAY_SERVICE);
        try{
            display=manager.createVirtualDisplay("MGHome.Navigation."+android.os.Process.myPid(),Math.max(1,width),Math.max(1,height),getResources().getDisplayMetrics().densityDpi,surface,DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC|DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY|DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION|256);
            if(display==null)throw new IllegalStateException("Firmware không hỗ trợ khung native");
            displayId=display.getDisplay().getDisplayId();connect();
        }catch(Exception error){failure(error,generation);}
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture value,int width,int height){if(display!=null)display.resize(Math.max(1,width),Math.max(1,height),getResources().getDisplayMetrics().densityDpi);}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture value){return destroyed;}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture value){}
    public void destroy(){
        if(destroyed)return;destroyed=true;connected=false;generation++;BridgeConnection.listeners.remove(bridgeChanged);worker.shutdownNow();
        if(display!=null){display.release();display=null;}if(surface!=null){surface.release();surface=null;}if(retained!=null){retained.release();retained=null;}
    }
}
