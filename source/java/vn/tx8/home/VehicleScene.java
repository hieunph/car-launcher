package vn.tx8.home;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/** Bounded bitmap turntable. Decode off-thread; gestures never send vehicle commands. */
final class VehicleScene extends FrameLayout {
    private final ThemePalette theme;
    private final SceneImage current,incoming;
    private final TextView[] tires=new TextView[4];
    private static final String[] TIRE_SHORT={"TT","TP","ST","SP"},TIRE_FULL={"Lốp trước trái","Lốp trước phải","Lốp sau trái","Lốp sau phải"};
    private final String[] tireValues={"— kPa","— kPa","— kPa","— kPa"},tireDetails={"Chưa có dữ liệu","Chưa có dữ liệu","Chưa có dữ liệu","Chưa có dữ liệu"};
    private final Paint tireLink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] wheelX=new float[4],wheelY=new float[4];
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(20*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getByteCount();}
    };
    private final GestureDetector gestures;
    private final int touchSlop;
    private volatile int generation;
    private volatile boolean released;
    private boolean topView,dragging,multiTouch,pinching;
    private final Object loadLock=new Object();
    private static final int[] NEAR={1,2,3,-1,-2,-3};
    private String pendingName;
    private int pendingToken,prefetchCenter=-1,prefetchOffset=NEAR.length,prefetchDirection=1,direction=1;
    private boolean workerRunning;
    private int selectedTire=-1,orbitIndex,gestureIndex,coastRemaining,coastDirection,coastDelay;
    private float gestureX,gestureY,zoom=1f,pinchSpan,pinchZoom;
    private String requested="";
    private String drawnAsset="";
    private ViewTreeObserver drawTree;
    private final ViewTreeObserver.OnDrawListener frameDrawn=this::markFrameDrawn;
    private IntConsumer rotate;
    private Runnable interaction=()->{};
    private DoubleConsumer zoomChanged=value->{};
    private final Runnable coast=new Runnable(){@Override public void run(){
        if(released||rotate==null||coastRemaining<=0)return;
        rotate.accept(wrap(orbitIndex+coastDirection));
        if(--coastRemaining>0){coastDelay+=6;main.postDelayed(this,coastDelay);}
    }};

    VehicleScene(Context context,ThemePalette theme,IntConsumer selectTire){
        super(context);this.theme=theme;touchSlop=ViewConfiguration.get(context).getScaledTouchSlop();
        current=image();incoming=image();addView(current,new LayoutParams(-1,-1));addView(incoming,new LayoutParams(-1,-1));incoming.setAlpha(0f);
        for(int i=0;i<tires.length;i++){
            final int index=i;TextView marker=new TextView(context);marker.setTextSize(12);marker.setTypeface(Typeface.create("sans-serif-medium",0));marker.setGravity(Gravity.CENTER);marker.setLineSpacing(dp(3),1);marker.setPadding(dp(6),dp(6),dp(6),dp(6));
            marker.setOnClickListener(v->selectTire.accept(index));UiMotion.feedback(marker,theme,14,.98f);marker.setVisibility(GONE);tires[i]=marker;addView(marker,new LayoutParams(dp(112),dp(62)));
        }
        tireReadings(tireValues,tireDetails);
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onDoubleTap(MotionEvent e){cancelCoast();interaction.run();return true;}
            @Override public boolean onDoubleTapEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_UP&&!multiTouch&&!dragging){setZoom(1f);multiTouch=true;}return true;}
            @Override public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy){
                if(multiTouch||!dragging||Math.abs(vx)<=Math.abs(vy)||!UiMotion.enabled(getContext()))return false;
                coastRemaining=Math.min(6,(int)(Math.abs(vx)/Math.max(dp(200),getWidth()*.35f)));
                if(coastRemaining>0){coastDirection=vx<0?1:-1;coastDelay=25;main.postDelayed(coast,coastDelay);}return true;
            }
        });
    }
    private static int wrap(int index){return OrbitFrames.wrap(index);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private SceneImage image(){SceneImage image=new SceneImage(getContext());image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return image;}
    void onInteraction(Runnable action){interaction=action;}
    void onZoom(DoubleConsumer action){zoomChanged=action;}
    float zoom(){return zoom;}
    void tireReadings(String[] values,String[] details){
        if(values.length!=4||details.length!=4)throw new IllegalArgumentException("Four tire readouts required");
        for(int i=0;i<4;i++){tireValues[i]=values[i];tireDetails[i]=details[i];String text=TIRE_SHORT[i]+"\n"+values[i];if(!text.contentEquals(tires[i].getText()))tires[i].setText(text);String description=TIRE_FULL[i]+". "+values[i]+". "+details[i]+". Chạm để xem chi tiết";if(!description.contentEquals(tires[i].getContentDescription()==null?"":tires[i].getContentDescription()))tires[i].setContentDescription(description);}
    }
    private void markFrameDrawn(){if(!released&&current.getDrawable()!=null)drawnAsset=current.asset;}
    boolean frameReady(int index){return OrbitFrames.asset(index).equals(drawnAsset);}
    void setZoom(float value){
        if(released)return;float next=Math.max(1f,Math.min(1.8f,value));if(Math.abs(next-zoom)<.001f)return;
        zoom=next;current.registerFrame();incoming.registerFrame();zoomChanged.accept(zoom);
    }
    private final class SceneImage extends ImageView {
        private Bitmap bitmap;private String asset="";
        SceneImage(Context context){super(context);setScaleType(ScaleType.FIT_CENTER);}
        void show(Bitmap value,String name){bitmap=value;asset=name;setImageBitmap(value);registerFrame();if(topView)updateMarkers();}
        void clear(){bitmap=null;asset="";setImageDrawable(null);}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);registerFrame();}
        private void registerFrame(){
            if(bitmap==null||!asset.startsWith(OrbitFrames.PREFIX)){setScaleType(ScaleType.FIT_CENTER);return;}
            int index=OrbitFrames.index(asset);int[] bounds=OrbitFrames.BOUNDS[index];
            float fit=Math.min(getWidth()/1536f,getHeight()/1024f),imageHeight=1024*fit;
            float sx=bitmap.getWidth()/1536f,sy=bitmap.getHeight()/1024f;
            // A rigid turntable keeps roof/contact height steady. Uniform scale preserves wheel/body proportions.
            float scale=imageHeight*.58f/((bounds[3]-bounds[1]+1)*sy);
            scale=Math.min(scale,getWidth()*.90f/((bounds[2]-bounds[0]+1)*sx));
            Matrix matrix=new Matrix();matrix.setScale(scale,scale);
            matrix.postTranslate(getWidth()/2f-(bounds[0]+bounds[2])*.5f*sx*scale,(getHeight()-imageHeight)/2f+imageHeight*.82f-bounds[3]*sy*scale);
            matrix.postScale(zoom,zoom,getWidth()/2f,getHeight()*.70f);
            setScaleType(ScaleType.MATRIX);setImageMatrix(matrix);
        }
    }
    void orbit(int index,IntConsumer action){
        int next=wrap(index),delta=wrap(next-orbitIndex);if(delta!=0)direction=delta<OrbitFrames.COUNT/2?1:-1;
        orbitIndex=next;if(action==null&&rotate!=null){cancelCoast();setZoom(1f);}rotate=action;setClickable(action!=null);setFocusable(action!=null);
    }
    private void cancelCoast(){main.removeCallbacks(coast);coastRemaining=0;}
    private float span(MotionEvent event){return (float)Math.hypot(event.getX(1)-event.getX(0),event.getY(1)-event.getY(0));}
    @Override public boolean onTouchEvent(MotionEvent event){
        if(rotate==null||released)return super.onTouchEvent(event);
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){cancelCoast();interaction.run();gestureX=event.getX();gestureY=event.getY();gestureIndex=orbitIndex;dragging=false;multiTouch=false;pinching=false;}
        gestures.onTouchEvent(event);
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_POINTER_DOWN:multiTouch=true;pinching=event.getPointerCount()==2;if(pinching){pinchSpan=span(event);pinchZoom=zoom;}cancelCoast();getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_POINTER_UP:pinching=false;return true;
            case MotionEvent.ACTION_MOVE:
                if(multiTouch){if(pinching&&event.getPointerCount()==2){float distance=span(event);if(pinchSpan<dp(20)){pinchSpan=distance;pinchZoom=zoom;}else setZoom(pinchZoom*distance/pinchSpan);}return true;}
                float dx=event.getX()-gestureX,dy=event.getY()-gestureY;
                if(!dragging&&Math.abs(dx)>touchSlop&&Math.abs(dx)>Math.abs(dy)){dragging=true;getParent().requestDisallowInterceptTouchEvent(true);}
                if(dragging){int steps=Math.round(-dx/Math.max(dp(16),getWidth()/(float)OrbitFrames.COUNT));int next=wrap(gestureIndex+steps);if(next!=orbitIndex)rotate.accept(next);}return true;
            case MotionEvent.ACTION_UP:if(!dragging&&!multiTouch)performClick();getParent().requestDisallowInterceptTouchEvent(false);return true;
            case MotionEvent.ACTION_CANCEL:cancelCoast();getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);if(rotate!=null){info.setScrollable(true);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}
    }
    @Override public boolean performAccessibilityAction(int action,Bundle arguments){
        if(rotate!=null&&(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)){cancelCoast();interaction.run();rotate.accept(wrap(orbitIndex+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1)));return true;}return super.performAccessibilityAction(action,arguments);
    }
    private Bitmap decode(String name){
        int resource=getResources().getIdentifier(name,"drawable",getContext().getPackageName());if(resource==0)return null;
        BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;if(name.startsWith(OrbitFrames.PREFIX))options.inSampleSize=2;
        Bitmap bitmap=BitmapFactory.decodeResource(getResources(),resource,options);if(bitmap!=null)bitmap.setDensity(Bitmap.DENSITY_NONE);return bitmap;
    }
    private void wakeLoader(){if(!workerRunning&&!released){workerRunning=true;decoder.execute(()->loadFrames());}}
    private void warmOrbit(int center){synchronized(loadLock){if(released)return;if(prefetchCenter!=center||prefetchDirection!=direction){prefetchCenter=center;prefetchDirection=direction;prefetchOffset=0;}wakeLoader();}}
    private void queueFrame(String name,int token){synchronized(loadLock){if(released)return;pendingName=name;pendingToken=token;wakeLoader();}}
    /** One active decode, one replaceable request. Visible requests precede neighbor prefetch. */
    private void loadFrames(){
        while(!released&&!Thread.currentThread().isInterrupted()){
            String name=null;int token=0;boolean visible=false;
            synchronized(loadLock){
                if(released){workerRunning=false;return;}
                if(pendingName!=null){name=pendingName;token=pendingToken;pendingName=null;visible=true;}
                else if(prefetchCenter>=0){while(prefetchOffset<NEAR.length){String candidate=OrbitFrames.asset(prefetchCenter+NEAR[prefetchOffset++]*prefetchDirection);if(cache.get(candidate)==null){name=candidate;break;}}}
                if(name==null){workerRunning=false;return;}
            }
            if(visible&&token!=generation)continue;
            Bitmap bitmap=cache.get(name);if(bitmap==null)bitmap=decode(name);
            if(bitmap!=null)synchronized(loadLock){if(!released)cache.put(name,bitmap);}
            if(visible&&bitmap!=null){final Bitmap decoded=bitmap;final int acceptedToken=token;main.post(()->{if(!released)display(decoded,acceptedToken);});}
        }
        synchronized(loadLock){workerRunning=false;}
    }
    void showAsset(String name,String description,boolean topView,int tire){
        if(released)return;boolean markersChanged=this.topView!=topView||selectedTire!=tire;this.topView=topView;selectedTire=tire;
        if(!description.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(description);
        if(markersChanged){updateMarkers();requestLayout();}
        if(name.equals(requested))return;requested=name;drawnAsset="";final int token=++generation;
        if(!name.startsWith(OrbitFrames.PREFIX))synchronized(loadLock){prefetchCenter=-1;prefetchOffset=NEAR.length;}
        Bitmap hit=cache.get(name);if(hit!=null){display(hit,token);return;}
        queueFrame(name,token);
    }
    private void display(Bitmap bitmap,int token){
        if(released||token!=generation)return;finishTransition();final String asset=requested;
        if(current.getDrawable()==null||asset.startsWith(OrbitFrames.PREFIX)||!UiMotion.enabled(getContext())){current.show(bitmap,asset);if(asset.startsWith(OrbitFrames.PREFIX))warmOrbit(OrbitFrames.index(asset));return;}
        incoming.show(bitmap,asset);incoming.setAlpha(0f);
        current.animate().alpha(0f).setDuration(220).setStartDelay(0).start();
        incoming.animate().alpha(1f).setDuration(220).setStartDelay(0).setListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator animation){if(released||token!=generation)return;current.animate().cancel();current.show(bitmap,asset);current.setAlpha(1f);incoming.clear();incoming.setAlpha(0f);incoming.animate().setListener(null);}
        }).start();
    }
    private void updateMarkers(){
        for(int i=0;i<tires.length;i++){
            TextView marker=tires[i];if(marker==null)continue;marker.setVisibility(topView&&current.asset.equals("mg_hs_inspect_tires")?VISIBLE:GONE);boolean selected=i==selectedTire;
            GradientDrawable background=new GradientDrawable();background.setColor(selected?theme.accent:theme.surface);background.setCornerRadius(dp(14));background.setStroke(dp(1),selected?theme.accent:theme.border);marker.setBackground(background);marker.setTextColor(selected?Color.WHITE:theme.text);marker.setSelected(selected);
        }
        invalidate();
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        float width=getWidth(),height=getHeight(),scale=Math.min(width/1536f,height/1024f),imageWidth=1536*scale,imageHeight=1024*scale;
        float ox=(width-imageWidth)/2f,oy=(height-imageHeight)/2f;
        float[] x={.37f,.63f,.37f,.63f},y={.26f,.26f,.75f,.75f};
        for(int i=0;i<tires.length;i++){wheelX[i]=ox+imageWidth*x[i];wheelY[i]=oy+imageHeight*y[i];float column=i%2==0?.19f:.81f;tires[i].setX(ox+imageWidth*column-dp(56));tires[i].setY(wheelY[i]-dp(31));}
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);if(!topView||!current.asset.equals("mg_hs_inspect_tires"))return;
        tireLink.setStrokeWidth(dp(1));for(int i=0;i<4;i++){tireLink.setColor(i==selectedTire?theme.accent:theme.secondary);float edge=i%2==0?tires[i].getX()+tires[i].getWidth():tires[i].getX();canvas.drawLine(edge,wheelY[i],wheelX[i],wheelY[i],tireLink);canvas.drawCircle(wheelX[i],wheelY[i],dp(3),tireLink);}
    }
    private void finishTransition(){incoming.animate().setListener(null).cancel();current.animate().cancel();if(incoming.bitmap!=null)current.show(incoming.bitmap,incoming.asset);current.setAlpha(1f);incoming.clear();incoming.setAlpha(0f);}
    void finishMotion(){cancelCoast();finishTransition();}
    void release(){if(released)return;released=true;generation++;if(drawTree!=null&&drawTree.isAlive())drawTree.removeOnDrawListener(frameDrawn);drawTree=null;finishMotion();synchronized(loadLock){pendingName=null;prefetchCenter=-1;}decoder.shutdownNow();main.removeCallbacksAndMessages(null);cache.evictAll();current.clear();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();drawTree=getViewTreeObserver();drawTree.addOnDrawListener(frameDrawn);}
    @Override protected void onDetachedFromWindow(){release();super.onDetachedFromWindow();}
}
