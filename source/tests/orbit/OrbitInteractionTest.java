package vn.tx8.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import vn.tx8.home.ThemePalette;
import vn.tx8.home.VehicleInspector;
import vn.tx8.vehicle.VehicleData;

/** Exercises vehicle views and the in-process CAN readout on the hidden Android device. */
public final class OrbitInteractionTest extends Instrumentation {
    private Activity activity;private VehicleInspector dialog;private android.app.AlertDialog popup;private View scene;private int checks;
    private boolean demo,protocol;private vn.tx8.vehicle.VehiclePanel vehiclePanel;private SharedPreferences prefs;private boolean hadReduced,oldReduced,hadUnit;private String oldUnit;
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);demo=arguments!=null&&"demo".equals(arguments.getString("mode"));protocol=arguments!=null&&"protocol".equals(arguments.getString("mode"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            prefs=getTargetContext().getSharedPreferences("tx8_home",0);hadReduced=prefs.contains("reduce_motion");oldReduced=prefs.getBoolean("reduce_motion",false);
            hadUnit=prefs.contains("tire_unit");oldUnit=prefs.getString("tire_unit","kpa");prefs.edit().putBoolean("reduce_motion",false).putString("tire_unit","kpa").commit();
            Intent intent=new Intent().setComponent(new ComponentName(getTargetContext().getPackageName(),"vn.tx8.home.HomeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(intent);waitForIdleSync();open();
            if(protocol){
                expect(containsText(dialog.getWindow().getDecorView(),"ELM327"),"engine cards name ELM327 even without a reading");
                press("Cửa & nắp");press("Capo");expect(containsText(dialog.getWindow().getDecorView(),"CAN chưa xác nhận"),"capo capability is explicitly unconfirmed");
                press("Áp suất lốp");awaitAsset("mg_hs_inspect_tires");
                expect(containsText(dialog.getWindow().getDecorView(),"Nhiệt độ:"),"selected tire includes temperature");
                expect(containsText(dialog.getWindow().getDecorView(),"CAN/TPMS"),"tire source explicitly CAN");saveScreenshot("tx8-tire-sources.png");
                ui(()->{dialog.dismiss();vehiclePanel=new vn.tx8.vehicle.VehiclePanel(activity,new ThemePalette(false,0xfff03a4a),false);vehiclePanel.show();});awaitVehiclePanel();
                View panel=vehiclePanel.getWindow().getDecorView();
                for(String field:new String[]{"Nhiệt độ lốp trước trái","Nhiệt độ lốp trước phải","Nhiệt độ lốp sau trái","Nhiệt độ lốp sau phải"})expect(containsText(panel,field),"temperature field "+field);
                for(String unused:new String[]{"Tải động cơ","Nhiệt độ khí nạp","Bướm ga","Điện áp tại cổng OBD"})expect(!containsText(panel,unused),"unused metric removed "+unused);
                ui(()->{vehiclePanel.dismiss();vehiclePanel=new vn.tx8.vehicle.VehiclePanel(activity,new ThemePalette(false,0xfff03a4a),true);vehiclePanel.show();});awaitVehiclePanel();panel=vehiclePanel.getWindow().getDecorView();
                expect(containsText(panel,"010C")&&containsText(panel,"0105")&&containsText(panel,"0142")&&containsText(panel,"012F"),"settings explain all four ELM327 PIDs");
                expect(containsText(panel,"WYN ·"),"speed remains separately attributed to WYN");saveScreenshot("tx8-source-settings.png");
                result.putString("stream","ORBIT_PROTOCOL_PASS "+checks+" source-label and navigation UI checks");
            }else if(demo){
                press("Đầu xe");for(int frame=0;frame<4;frame++)press("›");press("Mở rộng");awaitFrame(40);pause(600);
                android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();
                if(screenshot==null)throw new AssertionError("Demo screenshot missing");
                java.io.File output=new java.io.File(getTargetContext().getExternalFilesDir(null),"dense360-expanded.png");
                try(java.io.FileOutputStream stream=new java.io.FileOutputStream(output)){if(!screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream))throw new AssertionError("Screenshot compression failed");}finally{screenshot.recycle();}
                android.os.ParcelFileDescriptor command=getUiAutomation().executeShellCommand("screenrecord --size 1280x800 --bit-rate 3000000 --time-limit 8 /sdcard/mg-dense360-demo.mp4");
                pause(500);press("Xoay 360°");pause(9000);
                try(java.io.InputStream stream=new android.os.ParcelFileDescriptor.AutoCloseInputStream(command)){byte[] bytes=new byte[256];while(stream.read(bytes)!=-1){}}
                press("Thu gọn");pause(500);saveScreenshot("vehicle-overview.png");press("Áp suất lốp");awaitAsset("mg_hs_inspect_tires");pause(400);saveScreenshot("vehicle-tires.png");press("bar");pause(300);saveScreenshot("vehicle-tires-bar.png");
                ui(()->{dialog.dismiss();dialog=new VehicleInspector(activity,new ThemePalette(true,0xfff03a4a),-1);dialog.show();scene=findClass(dialog.getWindow().getDecorView(),"VehicleScene");});awaitFrame(30);pause(400);saveScreenshot("vehicle-overview-light.png");press("Áp suất lốp");awaitAsset("mg_hs_inspect_tires");pause(400);saveScreenshot("vehicle-tires-light.png");
                result.putString("stream","ORBIT_DEMO_PASS");
            }else{
            expect(angle()==30,"initial angle");
            expect(visible("Vòng tua động cơ"),"overview shows RPM card");
            expect(!visible("Cốp")&&!visible("Lốp"),"duplicate shortcuts are gone from the overview");
            press("Áp suất lốp");awaitAsset("mg_hs_inspect_tires");expect(visible("kPa")&&visible("bar")&&visible("psi"),"tire tab exposes unit selector");
            for(String unit:new String[]{"bar","psi","kPa"}){press(unit);expect(prefs.getString("tire_unit","").equals(unit.toLowerCase(java.util.Locale.ROOT)),"unit choice persists: "+unit);for(String tire:new String[]{"Lốp trước trái.","Lốp trước phải.","Lốp sau trái.","Lốp sau phải."}){View marker=findDescription(dialog.getWindow().getDecorView(),tire);expect(marker!=null&&marker.getContentDescription().toString().contains(unit),"scene label uses "+unit+": "+tire);}}
            press("Tổng quan");
            String[] names={"Đầu xe","Trái","Đuôi xe","Phải"};
            for(int i=0;i<4;i++){press(names[i]);expect(angle()==i*90,"preset "+names[i]);}
            press("Đầu xe");awaitFrame(0);
            float minHeight=Float.MAX_VALUE,maxHeight=0;for(int frame=1;frame<=36;frame++){press("›");int heading=(frame*10)%360;awaitFrame(heading);float height=bodyHeight(heading);minHeight=Math.min(minHeight,height);maxHeight=Math.max(maxHeight,height);}expect(maxHeight/minHeight<1.04f,"registered body height stays within4 percent across36 frames; ratio="+(maxHeight/minHeight));
            press("Trái");press("Phải");press("Đuôi xe");awaitFrame(180);
            final int[] cacheBytes={-1};ui(()->{try{java.lang.reflect.Field field=scene.getClass().getDeclaredField("cache");field.setAccessible(true);cacheBytes[0]=((android.util.LruCache<?,?>)field.get(scene)).size();}catch(Exception error){throw new AssertionError(error);}});expect(cacheBytes[0]>=0&&cacheBytes[0]<=20*1024*1024,"36-frame playback respects20MiB cache budget");
            press("Đầu xe");press("‹");expect(angle()==350,"reverse wraps at zero");press("›");expect(angle()==0,"forward wraps at350");
            drag(.25f,.65f,0);expect(angle()==220,"right drag rotates back fourteen frames");awaitFrame(220);
            drag(.65f,.25f,0);expect(angle()==0,"left drag returns to front");awaitFrame(0);
            drag(.5f,.501f,.25f);expect(angle()==0,"vertical drag does not rotate");
            flick(true);int atUp=angle();pause(850);int coast=((atUp-angle()+360)%360)/10;expect(atUp>180&&coast>0&&coast<=6,"right fling coasts in the drag direction");
            int stopped=angle();pause(500);expect(angle()==stopped,"fling stops without a render loop");
            press("Đầu xe");flick(false);atUp=angle();pause(850);coast=((angle()-atUp+360)%360)/10;expect(atUp>0&&atUp<180&&coast>0&&coast<=6,"left fling coasts in the drag direction");
            press("Đầu xe");flick(true);press("Đầu xe");pause(700);expect(angle()==0,"preset cancels pending inertia");ui(()->scene.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null));expect(angle()==10,"accessible forward rotation");ui(()->scene.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null));expect(angle()==0,"accessible reverse rotation");pause(250);float initialScale=scale();press("×1.0");pause(100);expect(has("×1.5")&&scale()>initialScale*1.4f,"zoom button changes actual image matrix");press("×1.5");expect(has("×1.0"),"zoom button resets");
            int before=angle();pinch(90,350);expect(!has("×1.0")&&angle()==before,"pinch enlarges image without rotating");
            pause(450);doubleTap();expect(has("×1.0"),"double tap resets pinch zoom");
            pinch(70,700);expect(has("×1.8"),"pinch zoom is capped");pinch(600,60);expect(has("×1.0"),"pinch cannot shrink below fit: "+zoomLabel());
            int width=scene.getWidth();press("Mở rộng");pause(120);expect(scene.getWidth()>width*1.5f&&!visible("Nguồn xe ↗"),"expanded view dedicates width to vehicle");press("Thu gọn");pause(120);expect(Math.abs(scene.getWidth()-width)<=2&&visible("Nguồn xe ↗"),"collapse restores telemetry panel");
            press("Đầu xe");press("Xoay 360°");pause(850);expect(has("Dừng xoay")&&angle()!=0,"one-turn animation advances");touch();int interrupted=angle();pause(750);expect(has("Xoay 360°")&&angle()==interrupted,"touch stops automatic turn");
            press("Xoay 360°");pause(430);press("Áp suất lốp");awaitAsset("mg_hs_inspect_tires");expect(scene.getContentDescription().toString().contains("được chọn"),"tire tab presents selectable tire view");
            View marker=findDescription(dialog.getWindow().getDecorView(),"Lốp trước phải.");ui(()->marker.performClick());expect(scene.getContentDescription().toString().toLowerCase().contains("trước phải"),"tire hotspot selects matching tire");
            press("Tổng quan");int afterTab=angle();pause(750);expect(angle()==afterTab&&has("Xoay 360°"),"tab change cancels automatic turn");
            press("Đầu xe");awaitFrame(0);
            final java.util.Set<String> drawn=java.util.concurrent.ConcurrentHashMap.newKeySet();
            final android.view.ViewTreeObserver.OnDrawListener[] observer={null};
            ui(()->{try{View image=((ViewGroup)scene).getChildAt(0);java.lang.reflect.Field field=image.getClass().getDeclaredField("asset");field.setAccessible(true);observer[0]=()->{try{drawn.add((String)field.get(image));}catch(Exception error){throw new AssertionError(error);}};scene.getViewTreeObserver().addOnDrawListener(observer[0]);}catch(Exception error){throw new AssertionError(error);}});
            press("Xoay 360°");for(int n=0;n<40&&has("Dừng xoay");n++)pause(200);
            ui(()->scene.getViewTreeObserver().removeOnDrawListener(observer[0]));
            expect(angle()==0&&has("Xoay 360°"),"one full turn finishes on its starting frame");
            expect(drawn.size()>=34,"automatic turn draws at least34 of36 distinct assets; got"+drawn.size());
            Bundle progress=new Bundle();progress.putString("stream","AUTO_DRAW_FRAMES "+drawn.size()+"/36");sendStatus(0,progress);
            press("Đầu xe");press("Xoay 360°");pause(420);ui(()->{popup=new android.app.AlertDialog.Builder(activity).setTitle("Orbit focus test").setPositiveButton("Close",null).create();popup.show();});for(int n=0;n<50&&!focused(popup.getWindow().getDecorView());n++)pause(100);expect(focused(popup.getWindow().getDecorView()),"popup receives window focus");int behindPopup=angle();pause(750);expect(angle()==behindPopup&&has("Xoay 360°"),"focus loss stops automatic turn; popup="+focused(popup.getWindow().getDecorView())+", scene="+focused(dialog.getWindow().getDecorView())+", spin="+has("Dừng xoay")+", angles="+behindPopup+"/"+angle());ui(()->popup.dismiss());pause(200);expect(has("Xoay 360°"),"focus return does not restart animation");
            press("Đầu xe");prefs.edit().putBoolean("reduce_motion",true).commit();pause(1100);expect(!enabled("Xoay 360°"),"reduced motion disables autoplay");press("›");expect(angle()==10,"manual rotation still works with reduced motion");
            prefs.edit().putBoolean("reduce_motion",false).commit();pause(1100);
            checkDoors();
            press("Tổng quan");press("Xoay 360°");ui(()->dialog.dismiss());pause(500);open();expect(angle()==30&&has("Xoay 360°"),"dismiss during animation and reopen cleanly");
            result.putString("stream","ORBIT_PASS "+checks+" Android interaction checks");}
        }catch(Throwable error){result.putString("stream","ORBIT_FAIL after "+checks+" checks\n"+android.util.Log.getStackTraceString(error));}
        finally{
            try{if(vehiclePanel!=null)ui(()->vehiclePanel.dismiss());if(popup!=null)ui(()->popup.dismiss());if(dialog!=null)ui(()->dialog.dismiss());}catch(Throwable ignored){}
            if(prefs!=null){SharedPreferences.Editor edit=prefs.edit();if(hadReduced)edit.putBoolean("reduce_motion",oldReduced);else edit.remove("reduce_motion");if(hadUnit)edit.putString("tire_unit",oldUnit);else edit.remove("tire_unit");edit.commit();}
        }
        finish(Activity.RESULT_OK,result);
    }
    private void checkDoors(){
        String prior=prefs.getString("vehicle_source",null);
        long token=VehicleData.beginCan();
        prefs.edit().putString("vehicle_source","can").commit();
        try{
            press("Cửa & nắp");
            expect(!has("Mở minh họa")&&!has("Đóng minh họa")&&!has("Theo trạng thái xe"),"simulation controls are absent");
            press("Capo");VehicleData.canDoor(token,0,1);awaitAsset("mg_hs_inspect_closed");
            expect(scene.getContentDescription().toString().equals("Capo. CAN chưa xác nhận"),"unknown bonnet is never shown as open");
            String[] doors={"Cửa trước trái","Cửa trước phải","Cửa sau trái","Cửa sau phải","Cốp sau"};
            String[] open={"door_fl","door_fr","door_rl","door_rr","tailgate"};
            String[] closed={"left_closed","right_closed","left_closed","right_closed","closed"};
            for(int i=0;i<doors.length;i++){
                press(doors[i]);awaitAsset("mg_hs_inspect_closed");
                expect(scene.getContentDescription().toString().equals(doors[i]+". Chưa có dữ liệu"),"selecting an unknown part preserves unknown status");
                VehicleData.canDoor(token,i+1,1);awaitAsset("mg_hs_inspect_"+open[i]);
                expect(scene.getContentDescription().toString().equals(doors[i]+". Mở"),"only an open CAN reading selects the open image");
                VehicleData.canDoor(token,i+1,0);awaitAsset("mg_hs_inspect_"+closed[i]);
                expect(scene.getContentDescription().toString().equals(doors[i]+". Đóng"),"closed CAN reading updates the selected part");
            }
            VehicleData.canDoor(token,2,1);VehicleData.canDoor(token,5,1);press("Tổng quan");
            expect(visible("1 cửa đang mở · Cốp đang mở"),"overview retains a contextual live door alert");
        }finally{
            VehicleData.endCan(token);
            SharedPreferences.Editor editor=prefs.edit();
            if(prior==null)editor.remove("vehicle_source");else editor.putString("vehicle_source",prior);
            editor.commit();
        }
    }
    private void awaitVehiclePanel(){for(int n=0;n<60&&!focused(vehiclePanel.getWindow().getDecorView());n++)pause(100);expect(focused(vehiclePanel.getWindow().getDecorView()),"vehicle panel visible and focused");pause(500);}
    private boolean containsText(View root,String part){if(root instanceof TextView&&((TextView)root).getText().toString().contains(part))return true;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),part))return true;}return false;}
    private void open(){ui(()->{dialog=new VehicleInspector(activity,new ThemePalette(false,0xfff03a4a),-1);dialog.show();scene=findClass(dialog.getWindow().getDecorView(),"VehicleScene");});pause(800);expect(scene!=null&&scene.getWidth()>0,"scene has a measured surface");for(int n=0;n<30&&scale()==0;n++)pause(100);expect(scale()>0,"vehicle bitmap decoded");realTap();for(int n=0;n<30&&!focused(dialog.getWindow().getDecorView());n++)pause(100);expect(focused(dialog.getWindow().getDecorView()),"scene window receives physical input focus");}
    private boolean focused(View view){final boolean[] value={false};ui(()->value[0]=view.hasWindowFocus());return value[0];}
    private void realTap(){final int[] pos=new int[2];ui(()->scene.getLocationOnScreen(pos));long t=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,pos[0]+scene.getWidth()*.5f,pos[1]+scene.getHeight()*.2f,0);e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(e,true);e.recycle();pause(80);}}
    private void ui(Runnable task){runOnMainSync(task);}
    private void pause(long ms){SystemClock.sleep(ms);}
    private void expect(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    private View findClass(View root,String name){if(root.getClass().getSimpleName().equals(name))return root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){View found=findClass(group.getChildAt(i),name);if(found!=null)return found;}}return null;}
    private View findText(View root,String text){if(root.getVisibility()!=View.VISIBLE)return null;if(root instanceof TextView&&((TextView)root).getText().toString().equals(text))return root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){View found=findText(group.getChildAt(i),text);if(found!=null)return found;}}return null;}
    private View findDescription(View root,String description){if(root.getVisibility()!=View.VISIBLE)return null;if((root.getContentDescription()==null?"":root.getContentDescription().toString()).startsWith(description))return root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){View found=findDescription(group.getChildAt(i),description);if(found!=null)return found;}}return null;}
    private void awaitAsset(String expected){for(int n=0;n<50&&!expected.equals(shownFrame());n++)pause(50);expect(expected.equals(shownFrame()),"actual pose asset "+expected);}
    private void saveScreenshot(String name)throws java.io.IOException{android.graphics.Bitmap bitmap=getUiAutomation().takeScreenshot();if(bitmap==null)throw new AssertionError("Missing screenshot");try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(getTargetContext().getExternalFilesDir(null),name))){if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new AssertionError("Screenshot compression failed");}finally{bitmap.recycle();}}
    private boolean has(String label){final boolean[] found={false};ui(()->found[0]=findText(dialog.getWindow().getDecorView(),label)!=null);return found[0];}
    private boolean visible(String label){final boolean[] found={false};ui(()->{View v=findText(dialog.getWindow().getDecorView(),label);found[0]=v!=null&&v.isShown();});return found[0];}
    private boolean enabled(String label){final boolean[] enabled={false};ui(()->{View v=findText(dialog.getWindow().getDecorView(),label);enabled[0]=v!=null&&v.isEnabled();});return enabled[0];}
    private void press(String label){ui(()->{View view=findText(dialog.getWindow().getDecorView(),label);if(view==null)throw new AssertionError("Missing control: "+label);while(!view.isClickable()&&view.getParent() instanceof View)view=(View)view.getParent();if(!view.isClickable()||!view.performClick())throw new AssertionError("Control does not accept click: "+label);});waitForIdleSync();}
    private float bodyHeight(int angle){final float[] height={0};ui(()->{try{ImageView image=(ImageView)((ViewGroup)scene).getChildAt(0);android.graphics.Bitmap bitmap=((android.graphics.drawable.BitmapDrawable)image.getDrawable()).getBitmap();Class<?> frames=Class.forName("vn.tx8.home.OrbitFrames");java.lang.reflect.Field field=frames.getDeclaredField("BOUNDS");field.setAccessible(true);int[] bounds=((int[][])field.get(null))[angle/10];float sx=bitmap.getWidth()/1536f,sy=bitmap.getHeight()/1024f;android.graphics.RectF rect=new android.graphics.RectF(bounds[0]*sx,bounds[1]*sy,bounds[2]*sx,bounds[3]*sy);image.getImageMatrix().mapRect(rect);height[0]=rect.height();}catch(Exception error){throw new AssertionError(error);}});return height[0];}
    private String shownFrame(){final String[] asset={""};ui(()->{try{View image=((ViewGroup)scene).getChildAt(0);java.lang.reflect.Field field=image.getClass().getDeclaredField("asset");field.setAccessible(true);asset[0]=(String)field.get(image);}catch(Exception error){throw new AssertionError(error);}});return asset[0];}
    private void awaitFrame(int angle){String expected=angle%30==0?String.format(java.util.Locale.ROOT,"mg_hs_orbit_%02d",angle/30):String.format(java.util.Locale.ROOT,"mg_hs_orbit_dense_%03d",angle);for(int n=0;n<40&&!expected.equals(shownFrame());n++)pause(50);expect(expected.equals(shownFrame())&&scale()>0,"actual decoded frame "+angle+" degrees");}
    private int angle(){String description=scene.getContentDescription().toString();java.util.regex.Matcher match=java.util.regex.Pattern.compile("góc nhìn (\\d+) độ").matcher(description);if(!match.find())throw new AssertionError("No orbit angle: "+description);return Integer.parseInt(match.group(1));}
    private String zoomLabel(){for(String label:new String[]{"×1.0","×1.1","×1.2","×1.3","×1.4","×1.5","×1.6","×1.7","×1.8"})if(has(label))return label;return "missing zoom control";}
    private float scale(){final float[] value={0};ui(()->{ImageView image=(ImageView)((ViewGroup)scene).getChildAt(0);if(image.getDrawable()!=null){float[] matrix=new float[9];image.getImageMatrix().getValues(matrix);value[0]=matrix[Matrix.MSCALE_X];}});return value[0];}
    private void event(long down,long when,int action,float x,float y){ui(()->{MotionEvent event=MotionEvent.obtain(down,when,action,x,y,0);scene.dispatchTouchEvent(event);event.recycle();});}
    private void touch(){long t=SystemClock.uptimeMillis();event(t,t,MotionEvent.ACTION_DOWN,scene.getWidth()*.5f,scene.getHeight()*.5f);event(t,t+20,MotionEvent.ACTION_UP,scene.getWidth()*.5f,scene.getHeight()*.5f);}
    private void drag(float from,float to,float vertical){long t=SystemClock.uptimeMillis();float y=scene.getHeight()*.45f;event(t,t,MotionEvent.ACTION_DOWN,scene.getWidth()*from,y);for(int i=1;i<=12;i++){pause(95);event(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,scene.getWidth()*(from+(to-from)*i/12),y+scene.getHeight()*vertical*i/12);}pause(120);event(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,scene.getWidth()*to,y+scene.getHeight()*vertical);pause(400);}
    private void flick(boolean right){long t=SystemClock.uptimeMillis()-40;float y=scene.getHeight()*.45f;float width=scene.getWidth();event(t,t,MotionEvent.ACTION_DOWN,width*(right?.25f:.75f),y);event(t,t+16,MotionEvent.ACTION_MOVE,width*(right?.4f:.6f),y);event(t,t+32,MotionEvent.ACTION_MOVE,width*(right?.55f:.45f),y);event(t,t+40,MotionEvent.ACTION_UP,width*(right?.55f:.45f),y);}
    private void doubleTap(){long t=SystemClock.uptimeMillis();float x=scene.getWidth()*.5f,y=scene.getHeight()*.4f;event(t,t,MotionEvent.ACTION_DOWN,x,y);pause(30);event(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y);pause(90);t=SystemClock.uptimeMillis();event(t,t,MotionEvent.ACTION_DOWN,x,y);pause(30);event(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y);pause(50);}
    private void pinchEvent(long down,int action,int count,float span){ui(()->{MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];for(int i=0;i<count;i++){props[i]=new MotionEvent.PointerProperties();props[i].id=i;props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;coords[i]=new MotionEvent.PointerCoords();coords[i].x=scene.getWidth()*.5f+(i==0?-span/2:span/2);coords[i].y=scene.getHeight()*.45f;coords[i].pressure=1;coords[i].size=1;}MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,count,props,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);scene.dispatchTouchEvent(event);event.recycle();});}
    private void pinch(float from,float to){long t=SystemClock.uptimeMillis();pinchEvent(t,MotionEvent.ACTION_DOWN,1,from);pinchEvent(t,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),2,from);for(int i=1;i<=8;i++){pause(25);pinchEvent(t,MotionEvent.ACTION_MOVE,2,from+(to-from)*i/8);}pinchEvent(t,MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),2,to);pinchEvent(t,MotionEvent.ACTION_UP,1,to);pause(100);}
}
