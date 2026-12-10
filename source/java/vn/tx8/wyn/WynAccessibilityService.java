package vn.tx8.wyn;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.List;

/** Passive, opt-in reader of the official WYN bubble only. No gestures, screenshots or user input. */
public final class WynAccessibilityService extends AccessibilityService {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private long session;
    private final Runnable readEvent=()->readBubble();
    private final Runnable tick=new Runnable(){@Override public void run(){readBubble();handler.postDelayed(this,1000);}};
    @Override protected void onServiceConnected(){session=WynData.STORE.begin();WynData.readerConnected=true;handler.post(tick);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){if(event!=null&&WynIntegration.PACKAGE.contentEquals(event.getPackageName()==null?"":event.getPackageName())){handler.removeCallbacks(readEvent);handler.postDelayed(readEvent,150);}}
    private void unavailable(String reason){WynData.STORE.clear(session);WynData.readerStatus=reason;}
    private void readBubble(){
        try{readBubbleNow();}catch(RuntimeException error){unavailable("Chưa đọc được cửa sổ WYN");}
    }
    private void readBubbleNow(){
        if(!getSharedPreferences("tx8_home",0).getBoolean("wyn_reader_enabled",false)){unavailable("Chưa bật đọc bong bóng WYN");return;}
        if(!((PowerManager)getSystemService(POWER_SERVICE)).isInteractive()){unavailable("Màn hình đang tắt");return;}
        if(!WynIntegration.trusted(this)){unavailable("Chưa xác minh được bản WYN chính thức");return;}
        List<AccessibilityWindowInfo> windows=getWindows();boolean bubbleFound=false;
        int screenArea=getResources().getDisplayMetrics().widthPixels*getResources().getDisplayMetrics().heightPixels;
        try{if(windows!=null)for(AccessibilityWindowInfo window:windows){
            // WYN APPLICATION_OVERLAY is reported as TYPE_SYSTEM. Exclude app dialogs too.
            if(window.getType()!=AccessibilityWindowInfo.TYPE_SYSTEM)continue;
            Rect area=new Rect();window.getBoundsInScreen(area);
            // Full WYN screens (account, settings, maps) are outside the reader's scope.
            if(area.width()<80||area.height()<40||(long)area.width()*area.height()>screenArea*.45f)continue;
            AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
            try{
                if(!WynIntegration.PACKAGE.contentEquals(root.getPackageName()==null?"":root.getPackageName()))continue;
                bubbleFound=true;List<String> labels=new ArrayList<>();collect(root,labels,new int[]{0});
                WynReading reading=WynUiParser.parse(labels,SystemClock.elapsedRealtime(),WynIntegration.knownBubbleLayout(this));
                if(reading!=null){WynData.STORE.accept(session,reading);WynData.readerStatus="Đang đọc bong bóng WYN";return;}
            }finally{root.recycle();}
        }
        }finally{if(windows!=null)for(AccessibilityWindowInfo window:windows)window.recycle();}
        unavailable(bubbleFound?"Bong bóng WYN chưa có nhãn dữ liệu phù hợp":"Chưa thấy bong bóng WYN");
    }
    private void collect(AccessibilityNodeInfo node,List<String> labels,int[] count){
        if(node==null||++count[0]>256||labels.size()>=64||node.isPassword()||node.isEditable()||!node.isVisibleToUser())return;
        if("android.webkit.WebView".contentEquals(node.getClassName()==null?"":node.getClassName()))return;
        CharSequence pkg=node.getPackageName();if(pkg!=null&&!WynIntegration.PACKAGE.contentEquals(pkg))return;
        add(labels,node.getText());if(node.getContentDescription()!=null&&!node.getContentDescription().equals(node.getText()))add(labels,node.getContentDescription());
        for(int i=0;i<node.getChildCount()&&count[0]<256&&labels.size()<64;i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)try{collect(child,labels,count);}finally{child.recycle();}}
    }
    private void add(List<String> labels,CharSequence value){if(value!=null&&value.length()>0&&value.length()<=160)labels.add(value.toString());}
    @Override public void onInterrupt(){unavailable("Đọc WYN đang tạm dừng");}
    private void stopReader(){handler.removeCallbacksAndMessages(null);WynData.STORE.end(session);WynData.readerConnected=false;WynData.readerStatus="Chưa bật kết nối WYN";}
    @Override public boolean onUnbind(Intent intent){stopReader();return super.onUnbind(intent);}
    @Override public void onDestroy(){stopReader();super.onDestroy();}
}
