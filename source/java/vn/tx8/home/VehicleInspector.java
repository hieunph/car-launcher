package vn.tx8.home;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import vn.tx8.vehicle.VehicleData;
import vn.tx8.vehicle.VehiclePanel;
import vn.tx8.vehicle.core.Metric;
import vn.tx8.vehicle.core.MgHsCanProfile;
import vn.tx8.vehicle.core.TelemetryStore;
import vn.tx8.vehicle.core.MetricReadout;



/** Vehicle illustrations follow the current telemetry. */
public final class VehicleInspector extends Dialog {
    private static final Metric[] TIRES={Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR};
    private static final String[] TIRE_NAMES={"Trước trái","Trước phải","Sau trái","Sau phải"};
    private static final String[] DOOR_NAMES={"Capo","Cửa trước trái","Cửa trước phải","Cửa sau trái","Cửa sau phải","Cốp sau"};
    private static final String[] OPEN_ASSETS={"hood","door_fl","door_fr","door_rl","door_rr","tailgate"};
    private final Activity activity;
    private final ThemePalette theme;
    private final VehicleScene scene;
    private final LinearLayout details;
    private final TextView sceneTitle,sceneNote,doorAlert;
    private final LinearLayout orbitControls;
    private final FrameLayout visual;
    private final ScrollView detailScroll;
    private final TextView expandControl,spinControl,zoomControl;
    private final TextView[] pressureUnits=new TextView[3];
    private final TextView[] presets=new TextView[4];
    private final TextView[] tabs=new TextView[3],doorReadings=new TextView[6];
    private final View[] tireCards=new View[4],doorCards=new View[6];
    private final Map<Metric,TextView[]> readings=new EnumMap<>(Metric.class);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int tab,selectedTire,selectedDoor=1,orbitIndex=3;
    private boolean expanded,spinning;
    private int spinRemaining,paintedPreset=-2;
    private long spinFrameStarted;
    private final Runnable spin=new Runnable(){@Override public void run(){
        if(!spinning||!isShowing()||tab!=0||!UiMotion.enabled(activity)){stopSpin();return;}
        if(!scene.frameReady(orbitIndex)){if(android.os.SystemClock.uptimeMillis()-spinFrameStarted>2000)stopSpin();else handler.postDelayed(this,16);return;}
        if(spinRemaining<=0){stopSpin();return;}
        orbitIndex=OrbitFrames.wrap(orbitIndex+1);renderOrbit();
        spinRemaining--;spinFrameStarted=android.os.SystemClock.uptimeMillis();handler.postDelayed(this,100);
    }};
    private TextView selectedPressure,selectedSource;
    private final Runnable tick=new Runnable(){@Override public void run(){if(isShowing()){render();handler.postDelayed(this,1000);}}};

    public VehicleInspector(Activity activity,ThemePalette theme,int initialTire){
        super(activity);this.activity=activity;this.theme=theme;
        selectedTire=Math.max(0,Math.min(3,initialTire));tab=initialTire>=0?1:0;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=column();body.setPadding(dp(24),dp(20),dp(24),dp(20));body.setBackground(surface(theme.background,theme.border,26));
        LinearLayout header=row();LinearLayout titles=column();
        TextView heading=text("Thông tin MG HS",25,theme.text);heading.setTypeface(Typeface.create("sans-serif-medium",0));titles.addView(heading);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));expandControl=button("Mở rộng",()->setExpanded(!expanded));LinearLayout.LayoutParams expandSize=new LinearLayout.LayoutParams(dp(116),dp(48));expandSize.rightMargin=dp(8);header.addView(expandControl,expandSize);header.addView(button("Đóng",()->dismiss()),new LinearLayout.LayoutParams(dp(84),dp(48)));body.addView(header);gap(body,20);
        LinearLayout navigation=row();String[] names={"Tổng quan","Áp suất lốp","Cửa & nắp"};
        for(int i=0;i<3;i++){final int index=i;TextView control=button(names[i],()->switchTab(index));tabs[i]=control;LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(48),1);if(i<2)size.rightMargin=dp(8);navigation.addView(control,size);}body.addView(navigation);gap(body,18);
        LinearLayout content=row();content.setGravity(Gravity.TOP);body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        visual=new FrameLayout(activity);visual.setBackground(surface(theme.surface,theme.border,22));LinearLayout.LayoutParams visualSize=new LinearLayout.LayoutParams(0,-1,.62f);visualSize.rightMargin=dp(18);content.addView(visual,visualSize);
        scene=new VehicleScene(activity,theme,index->{selectedTire=index;updateTireSelection();render();});
        FrameLayout.LayoutParams sceneSize=new FrameLayout.LayoutParams(-1,-1);sceneSize.setMargins(dp(4),dp(4),dp(4),dp(90));visual.addView(scene,sceneSize);
        doorAlert=text("",12,theme.light?0xff8a4b0c:0xffffca82);
        doorAlert.setPadding(dp(12),dp(8),dp(12),dp(8));
        doorAlert.setBackground(surface(theme.inset,theme.border,12));
        doorAlert.setVisibility(View.GONE);
        FrameLayout.LayoutParams alertSize=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);
        alertSize.setMargins(dp(14),dp(14),dp(14),0);visual.addView(doorAlert,alertSize);
        LinearLayout caption=column();caption.setPadding(dp(20),dp(10),dp(20),dp(18));LinearLayout captionHead=row();sceneTitle=text("",18,theme.text);sceneTitle.setTypeface(Typeface.create("sans-serif-medium",0));captionHead.addView(sceneTitle,new LinearLayout.LayoutParams(0,-2,1));orbitControls=row();TextView previous=button("‹",()->rotateTo(orbitIndex-1)),next=button("›",()->rotateTo(orbitIndex+1));previous.setContentDescription("Xoay xe về góc trước");next.setContentDescription("Xoay xe về góc tiếp theo");orbitControls.addView(previous,new LinearLayout.LayoutParams(dp(48),dp(48)));LinearLayout.LayoutParams nextSize=new LinearLayout.LayoutParams(dp(48),dp(48));nextSize.leftMargin=dp(6);orbitControls.addView(next,nextSize);captionHead.addView(orbitControls);caption.addView(captionHead);gap(caption,7);sceneNote=text("",12,theme.secondary);sceneNote.setLineSpacing(dp(3),1);caption.addView(sceneNote);visual.addView(caption,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        spinControl=button("Xoay 360°",()->{if(spinning)stopSpin();else startSpin();});LinearLayout.LayoutParams spinSize=new LinearLayout.LayoutParams(dp(100),dp(48));spinSize.leftMargin=dp(6);orbitControls.addView(spinControl,1,spinSize);
        zoomControl=button("×1.0",()->{stopSpin();scene.finishMotion();scene.setZoom(scene.zoom()>1.01f?1f:1.5f);});LinearLayout.LayoutParams zoomSize=new LinearLayout.LayoutParams(dp(64),dp(48));zoomSize.leftMargin=dp(6);orbitControls.addView(zoomControl,zoomSize);zoomControl.setContentDescription("Phóng to hoặc đặt lại kích thước xe");scene.onInteraction(()->stopSpin());scene.onZoom(value->update(zoomControl,String.format(Locale.ROOT,"×%.1f",value)));
        detailScroll=new ScrollView(activity);detailScroll.setFillViewport(true);detailScroll.setClipToPadding(false);details=column();details.setPadding(0,0,dp(4),0);detailScroll.addView(details);content.addView(detailScroll,new LinearLayout.LayoutParams(0,-1,.38f));
        setContentView(body);Window window=getWindow();if(window!=null)window.setWindowAnimations(UiMotion.enabled(activity)?activity.getResources().getIdentifier("PanelMotion","style",activity.getPackageName()):0);
        switchTab(tab);
    }
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private LinearLayout row(){LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.HORIZONTAL);view.setGravity(Gravity.CENTER_VERTICAL);return view;}
    private TextView text(String value,int size,int color){TextView view=new TextView(activity);view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setIncludeFontPadding(false);return view;}
    private GradientDrawable surface(int fill,int border,int radius){GradientDrawable drawable=new GradientDrawable();drawable.setColor(fill);drawable.setCornerRadius(dp(radius));drawable.setStroke(dp(1),border);return drawable;}
    private void gap(LinearLayout parent,int height){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(height)));}
    private TextView button(String label,Runnable action){TextView view=text(label,14,theme.text);view.setGravity(Gravity.CENTER);view.setPadding(dp(10),dp(4),dp(10),dp(4));view.setBackground(surface(theme.surface,theme.border,14));view.setOnClickListener(v->action.run());UiMotion.feedback(view,theme,14,.98f);return view;}
    private void label(String title){TextView heading=text(title,18,theme.text);heading.setTypeface(Typeface.create("sans-serif-medium",0));details.addView(heading);gap(details,12);}
    private void note(String value){TextView note=text(value,12,theme.secondary);note.setLineSpacing(dp(4),1);details.addView(note);gap(details,12);}
    private void switchTab(int index){
        stopSpin();scene.finishMotion();if(index!=0&&expanded)setExpanded(false);UiMotion.finishEntrance(details);tab=index;readings.clear();selectedPressure=null;selectedSource=null;java.util.Arrays.fill(presets,null);paintedPreset=-2;
        java.util.Arrays.fill(tireCards,null);java.util.Arrays.fill(pressureUnits,null);java.util.Arrays.fill(doorCards,null);java.util.Arrays.fill(doorReadings,null);details.removeAllViews();
        for(int i=0;i<tabs.length;i++){boolean selected=i==tab;tabs[i].setSelected(selected);tabs[i].setTextColor(selected?theme.accent:theme.secondary);tabs[i].setBackground(surface(selected?theme.inset:theme.surface,selected?theme.accent:theme.border,14));}
        if(tab==0)overview();else if(tab==1)tires();else doors();render();
    }
    private void rotateTo(int index){scene.finishMotion();rotateFromGesture(index);}
    private void rotateFromGesture(int index){stopSpin();orbitIndex=OrbitFrames.wrap(index);renderOrbit();}
    private void startSpin(){if(tab!=0||!UiMotion.enabled(activity))return;scene.finishMotion();stopSpin();spinning=true;spinRemaining=OrbitFrames.COUNT;spinFrameStarted=android.os.SystemClock.uptimeMillis();update(spinControl,"Dừng xoay");handler.postDelayed(spin,100);}
    private void stopSpin(){handler.removeCallbacks(spin);spinning=false;if(spinControl!=null)update(spinControl,"Xoay 360°");}
    private void setExpanded(boolean value){
        stopSpin();scene.finishMotion();scene.setZoom(value?1.4f:1f);expanded=value;detailScroll.setVisibility(value?View.GONE:View.VISIBLE);LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)visual.getLayoutParams();size.weight=value?1f:.62f;size.rightMargin=value?0:dp(18);visual.setLayoutParams(size);update(expandControl,value?"Thu gọn":"Mở rộng");
    }
    private void renderDoorAlert(String mode){
        if(tab!=0){doorAlert.setVisibility(View.GONE);return;}
        int open=0;
        for(int i=1;i<=4;i++)if(VehicleData.doorState(i,mode)==1)open++;
        String text=open>0?open+" cửa đang mở":"";
        if(VehicleData.doorState(5,mode)==1)text+=(text.isEmpty()?"":" · ")+"Cốp đang mở";
        update(doorAlert,text);
        doorAlert.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void overview(){
        LinearLayout views=row();String[] names={"Đầu xe","Trái","Đuôi xe","Phải"};for(int i=0;i<4;i++){final int index=i*(OrbitFrames.COUNT/4);TextView preset=button(names[i],()->rotateTo(index));presets[i]=preset;LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(40),1);if(i<3)size.rightMargin=dp(6);views.addView(preset,size);}details.addView(views);gap(details,8);note("Chọn góc nhìn · Kéo trên xe để xoay.");
        LinearLayout heading=row();TextView title=text("Thông số hiện tại",18,theme.text);title.setTypeface(Typeface.create("sans-serif-medium",0));heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));TextView setup=button("Nguồn xe ↗",()->{dismiss();new VehiclePanel(activity,theme,true).show();});setup.setTextSize(12);heading.addView(setup,new LinearLayout.LayoutParams(dp(112),dp(44)));details.addView(heading);gap(details,8);
        Metric[] metrics={Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL};
        for(int r=0;r<2;r++){LinearLayout line=row();for(int c=0;c<2;c++){Metric metric=metrics[r*2+c];LinearLayout card=column();card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackground(surface(theme.surface,theme.border,16));card.addView(text(metric.title,12,theme.secondary));gap(card,6);TextView value=text("—",23,theme.text);card.addView(value);gap(card,5);TextView source=text("",10,theme.secondary);source.setMaxLines(2);source.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(source);readings.put(metric,new TextView[]{value,source});LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(108),1);if(c==0)size.rightMargin=dp(8);line.addView(card,size);}details.addView(line);gap(details,8);}
        TextView more=button("Tất cả thông số xe  ↗",()->{dismiss();new VehiclePanel(activity,theme,false).show();});details.addView(more,new LinearLayout.LayoutParams(-1,dp(48)));
    }
    private void tires(){
        label("Chọn lốp cần xem");
        LinearLayout units=row();PressureUnit[] choices=PressureUnit.values();for(int i=0;i<choices.length;i++){final PressureUnit unit=choices[i];TextView control=button(unit.label,()->{activity.getSharedPreferences("tx8_home",0).edit().putString("tire_unit",unit.id).apply();render();});pressureUnits[i]=control;LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(40),1);if(i<2)size.rightMargin=dp(6);units.addView(control,size);}details.addView(units);gap(details,10);
        for(int r=0;r<2;r++){LinearLayout line=row();for(int c=0;c<2;c++){final int index=r*2+c;LinearLayout card=column();card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(14),dp(12),dp(14),dp(12));card.addView(text(TIRE_NAMES[index],12,theme.secondary));gap(card,8);TextView value=text("—",24,theme.text);card.addView(value);gap(card,5);TextView source=text("",10,theme.secondary);card.addView(source);readings.put(TIRES[index],new TextView[]{value,source});card.setOnClickListener(v->{selectedTire=index;updateTireSelection();render();});UiMotion.feedback(card,theme,16,.98f);tireCards[index]=card;LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(100),1);if(c==0)size.rightMargin=dp(8);line.addView(card,size);}details.addView(line);gap(details,8);}
        gap(details,4);selectedPressure=text("— kPa",28,theme.text);selectedPressure.setTypeface(Typeface.create("sans-serif-medium",0));details.addView(selectedPressure);gap(details,6);selectedSource=text("",12,theme.secondary);selectedSource.setLineSpacing(dp(4),1);details.addView(selectedSource);gap(details,12);
        note("Chạm vào từng lốp để xem áp suất, nhiệt độ và cảnh báo từ CAN.");
        updateTireSelection();
    }
    private void updateTireSelection(){for(int i=0;i<tireCards.length;i++)if(tireCards[i]!=null){boolean selected=i==selectedTire;tireCards[i].setSelected(selected);tireCards[i].setBackground(surface(selected?theme.inset:theme.surface,selected?theme.accent:theme.border,16));}}
    private void doors(){
        label("Cửa, capo & cốp");
        for(int i=0;i<6;i++){final int index=i;LinearLayout item=row();item.setPadding(dp(14),dp(9),dp(14),dp(9));TextView name=text(DOOR_NAMES[i],14,theme.text);item.addView(name,new LinearLayout.LayoutParams(0,-2,1));TextView value=text("—",12,theme.secondary);item.addView(value);doorReadings[i]=value;doorCards[i]=item;item.setOnClickListener(v->{selectedDoor=index;updateDoorSelection();render();});UiMotion.feedback(item,theme,14,.985f);details.addView(item,new LinearLayout.LayoutParams(-1,dp(48)));gap(details,6);}
        updateDoorSelection();
    }
    private void updateDoorSelection(){for(int i=0;i<doorCards.length;i++)if(doorCards[i]!=null){boolean selected=i==selectedDoor;doorCards[i].setSelected(selected);doorCards[i].setBackground(surface(selected?theme.inset:theme.surface,selected?theme.accent:theme.border,14));}}
    private String mode(){return activity.getSharedPreferences("tx8_home",0).getString("vehicle_source","auto");}
    private PressureUnit pressureUnit(){return PressureUnit.from(activity.getSharedPreferences("tx8_home",0).getString("tire_unit","kpa"));}
    private String pressure(TelemetryStore.Reading reading){return pressureUnit().value(reading==null?null:reading.value);}
    private String doorStatus(int state){return state<0?"Chưa có dữ liệu":state==1?"Mở":"Đóng";}
    private void update(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    /** Rotation updates the image/caption only; telemetry stays on the one-second observer. */
    private void renderOrbit(){
        if(tab!=0)return;
        scene.orbit(orbitIndex,index->rotateFromGesture(index));
        int angle=OrbitFrames.angle(orbitIndex);
        scene.showAsset(OrbitFrames.asset(orbitIndex),"MG HS, góc nhìn "+angle+" độ. Kéo ngang để xoay; chụm hai ngón để thu phóng",false,-1);
        update(sceneTitle,"MG HS · "+angle+"°");update(sceneNote,"Kéo để xoay · Chụm để thu/phóng · Chạm 2 lần để đặt lại");
        boolean motion=UiMotion.enabled(activity);spinControl.setEnabled(motion);spinControl.setAlpha(motion?1f:.45f);
        int selected=orbitIndex%(OrbitFrames.COUNT/4)==0?orbitIndex/(OrbitFrames.COUNT/4):-1;
        if(selected!=paintedPreset){paintedPreset=selected;for(int i=0;i<presets.length;i++)if(presets[i]!=null){boolean active=selected==i;presets[i].setSelected(active);presets[i].setTextColor(active?theme.accent:theme.secondary);presets[i].setBackground(surface(active?theme.inset:theme.surface,active?theme.accent:theme.border,14));}}
    }
    private void render(){
        String mode=mode();renderDoorAlert(mode);
        if(tab==0)for(Map.Entry<Metric,TextView[]> entry:readings.entrySet()){
            MetricReadout readout=VehicleData.readout(entry.getKey(),mode);
            update(entry.getValue()[0],readout.value());
            update(entry.getValue()[1],readout.detail());
        }
        orbitControls.setVisibility(tab==0?View.VISIBLE:View.GONE);expandControl.setVisibility(tab==0?View.VISIBLE:View.GONE);if(tab!=0)scene.orbit(orbitIndex,null);
        if(tab==0)renderOrbit();
        else if(tab==1){
            MetricReadout selected=VehicleData.readout(TIRES[selectedTire],mode);
            scene.showAsset("mg_hs_inspect_tires",TIRES[selectedTire].title+" đang được chọn",true,selectedTire);
            update(sceneTitle,TIRES[selectedTire].title);update(sceneNote,"TT / TP: trước trái / phải  ·  ST / SP: sau trái / phải");
            update(selectedPressure,pressure(selected.snapshot.reading));
            MetricReadout temperature=VehicleData.readout(MgHsCanProfile.TEMPERATURES[selectedTire],mode);
            String summary=selected.detail()+"\nNhiệt độ "+temperature.value()+" · "+temperature.detail();
            String[] values=new String[4],details=new String[4];
            for(int i=0;i<4;i++){
                TextView[] card=readings.get(TIRES[i]);
                MetricReadout readout=VehicleData.readout(TIRES[i],mode);
                values[i]=pressure(readout.snapshot.reading);
                boolean warning=VehicleData.STORE.get(MgHsCanProfile.TIRE_ALARMS[i],mode)!=null;
                details[i]=warning?"Cảnh báo lốp · CAN":readout.detail();
                update(card[0],values[i]);
                update(card[1],details[i]);
                card[1].setTextColor(warning?doorAlert.getCurrentTextColor():theme.secondary);
                tireCards[i].setContentDescription(TIRES[i].title+". "+values[i]+". "+details[i]);
                if(warning&&i==selectedTire)summary+="\n"+details[i];
            }
            update(selectedSource,summary);
            scene.tireReadings(values,details);
            for(int i=0;i<pressureUnits.length;i++){boolean active=PressureUnit.values()[i]==pressureUnit();pressureUnits[i].setSelected(active);pressureUnits[i].setTextColor(active?theme.accent:theme.secondary);pressureUnits[i].setBackground(surface(active?theme.inset:theme.surface,active?theme.accent:theme.border,14));}
        }
        else renderDoors(mode);
    }
    private void renderDoors(String mode){
        int selectedState=-1;
        for(int i=0;i<doorReadings.length;i++){
            int state=VehicleData.doorState(i,mode);
            if(i==selectedDoor)selectedState=state;
            String status=i==0?"CAN chưa xác nhận":doorStatus(state);
            update(doorReadings[i],status);
            doorReadings[i].setTextColor(state==1?(theme.light?0xff8a4b0c:0xffffca82):theme.secondary);
            doorCards[i].setContentDescription(DOOR_NAMES[i]+". "+status);
        }
        String name=DOOR_NAMES[selectedDoor];
        String state=selectedDoor==0?"CAN chưa xác nhận":doorStatus(selectedState);
        String closed=(selectedDoor==1||selectedDoor==3)?"mg_hs_inspect_left_closed":(selectedDoor==2||selectedDoor==4)?"mg_hs_inspect_right_closed":"mg_hs_inspect_closed";
        String asset=selectedState==1?"mg_hs_inspect_"+OPEN_ASSETS[selectedDoor]:selectedState==0?closed:"mg_hs_inspect_closed";
        scene.showAsset(asset,name+". "+state,false,-1);
        update(sceneTitle,name);
        update(sceneNote,selectedState<0?state:"CAN · "+state);
    }
    @Override public void show(){super.show();Window window=getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.6f);window.setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.92f),(int)(activity.getResources().getDisplayMetrics().heightPixels*.88f));}handler.removeCallbacks(tick);handler.post(tick);}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);handler.removeCallbacks(tick);if(focused&&isShowing())handler.post(tick);else{stopSpin();scene.finishMotion();}}
    @Override protected void onStop(){stopSpin();handler.removeCallbacks(tick);scene.release();super.onStop();}
}
