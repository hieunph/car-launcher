package vn.tx8.vehicle;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import vn.tx8.home.ThemePalette;
import vn.tx8.home.PressureUnit;
import vn.tx8.vehicle.core.*;

/** Vehicle information lives behind the car image; setup stays in launcher Settings. */
public final class VehiclePanel extends Dialog {
    private static final String CAN_PACKAGE="com.syu.canbus";
    private static final String CLIMATE_ACTION="com.syu.canbus.enter.air";
    private static final String CLIMATE_RECEIVER="com.syu.canbus.Receiver";
    private final Activity activity;private final ThemePalette theme;private final LinearLayout body;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<Metric,TextView[]> cards=new EnumMap<>(Metric.class);
    private TextView can,obd,doors;
    private View climateShortcut;
    private final Runnable update=new Runnable(){public void run(){if(isShowing()){render();handler.postDelayed(this,1000);}}};
    public VehiclePanel(Activity activity,ThemePalette theme,boolean settings){
        super(activity);this.activity=activity;this.theme=theme;requestWindowFeature(Window.FEATURE_NO_TITLE);
        body=column();body.setPadding(dp(28),dp(24),dp(28),dp(22));body.setBackground(surface(theme.background,theme.border,22));setContentView(body);
        LinearLayout head=row();TextView title=text(settings?"Nguồn thông tin xe":"Thông tin xe",24,theme.text);title.setTypeface(Typeface.create("sans-serif-medium",0));head.addView(title,new LinearLayout.LayoutParams(0,-2,1));head.addView(button("Đóng",()->dismiss()),new LinearLayout.LayoutParams(dp(80),dp(42)));body.addView(head);gap(body,16);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);LinearLayout content=column();scroll.addView(content);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(settings)settings(content);else information(content);
        setOnDismissListener(d->handler.removeCallbacks(update));
    }
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String value,int size,int color){TextView t=new TextView(activity);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setIncludeFontPadding(false);return t;}
    private GradientDrawable surface(int color,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),border);return d;}
    private void gap(LinearLayout parent,int height){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(height)));}
    private TextView button(String label,Runnable action){TextView t=text(label,15,theme.text);t.setGravity(Gravity.CENTER);t.setBackground(surface(theme.surface,theme.border,12));t.setOnClickListener(v->action.run());t.setContentDescription(label);return t;}
    private void fullButton(LinearLayout p,String label,Runnable action){p.addView(button(label,action),new LinearLayout.LayoutParams(-1,dp(52)));gap(p,10);}
    private Intent nativeClimateIntent(){
        PackageManager packages=activity.getPackageManager();
        if(packages.checkSignatures("android",CAN_PACKAGE)!=PackageManager.SIGNATURE_MATCH)return null;
        Intent request=new Intent(CLIMATE_ACTION).setPackage(CAN_PACKAGE);
        for(ResolveInfo result:packages.queryBroadcastReceivers(request,0)){
            ActivityInfo receiver=result.activityInfo;
            if(receiver==null||!receiver.exported||!CLIMATE_RECEIVER.equals(receiver.name))continue;
            if((receiver.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0)continue;
            if(receiver.permission!=null&&activity.checkSelfPermission(receiver.permission)!=PackageManager.PERMISSION_GRANTED)continue;
            return request.setClassName(CAN_PACKAGE,receiver.name);
        }
        return null;
    }
    private void openNativeClimate(Intent intent){
        if(!MgHsCanProfile.matches(VehicleData.canProfile))return;
        try{activity.sendBroadcast(intent);}
        catch(SecurityException error){
            Toast.makeText(activity,"TX8 chưa cho phép mở bảng điều hòa",Toast.LENGTH_SHORT).show();
        }
    }
    private void information(LinearLayout content){
        can=text("",14,theme.secondary);obd=text("",14,theme.secondary);content.addView(can);gap(content,8);content.addView(obd);gap(content,20);
        Metric[] values={Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL,Metric.HVAC_LEFT,Metric.HVAC_RIGHT,Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR,Metric.TIRE_TEMP_FL,Metric.TIRE_TEMP_FR,Metric.TIRE_TEMP_RL,Metric.TIRE_TEMP_RR};
        Intent climate=nativeClimateIntent();
        for(int i=0;i<values.length;i+=2){
            LinearLayout line=row();
            for(int j=i;j<Math.min(i+2,values.length);j++){
                Metric metric=values[j];
                LinearLayout card=column();
                card.setPadding(dp(18),dp(16),dp(18),dp(16));
                card.setBackground(surface(theme.surface,theme.border,16));
                card.addView(text(metric.title,14,theme.secondary));gap(card,12);
                TextView value=text("—",26,theme.text);card.addView(value);gap(card,7);
                TextView source=text("Chưa có dữ liệu",11,theme.secondary);card.addView(source);
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(114),1);
                if(j==i)size.rightMargin=dp(12);
                line.addView(card,size);cards.put(metric,new TextView[]{value,source});
            }
            if(i==values.length-1)line.addView(new View(activity),new LinearLayout.LayoutParams(0,1,1));
            content.addView(line);gap(content,12);
            if(values[i]==Metric.HVAC_LEFT&&climate!=null){
                climateShortcut=button("Mở bảng điều hòa TX8 ↗",()->openNativeClimate(climate));
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,dp(52));
                size.bottomMargin=dp(12);
                content.addView(climateShortcut,size);
            }
        }
        content.addView(text("Trạng thái cửa · CAN",16,theme.text));gap(content,10);doors=text("",13,theme.secondary);doors.setLineSpacing(dp(4),1);content.addView(doors);gap(content,20);
        TextView note=text("CAN cung cấp cửa, cốp, thông tin lốp và nhiệt độ đặt điều hòa theo profile MG HS RZC. ELM327 cung cấp vòng tua, nước làm mát, điện áp ECU và mức nhiên liệu khi ECU hỗ trợ. Dữ liệu thiếu hoặc hết hạn hiện —.",12,theme.secondary);note.setLineSpacing(dp(5),1);content.addView(note);
    }
    private void updateText(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private void render(){
        if(can==null)return;
        if(climateShortcut!=null)climateShortcut.setVisibility(MgHsCanProfile.matches(VehicleData.canProfile)?View.VISIBLE:View.GONE);
        String mode=activity.getSharedPreferences("tx8_home",0).getString("vehicle_source","auto");
        updateText(can,"CAN  ·  "+("off".equals(mode)?"Đã tắt":VehicleData.canStatus));updateText(obd,"OBD / ELM327  ·  "+("off".equals(mode)?"Đã tắt":VehicleData.obdStatus));
        for(Map.Entry<Metric,TextView[]> entry:cards.entrySet()){
            Metric metric=entry.getKey();TextView[] labels=entry.getValue();
            MetricReadout readout=VehicleData.readout(metric,mode);PressureUnit unit=PressureUnit.from(activity.getSharedPreferences("tx8_home",0).getString("tire_unit","kpa"));updateText(labels[0],MgHsCanProfile.isPressure(metric)?unit.value(readout.snapshot.reading==null?null:readout.snapshot.reading.value):readout.value());updateText(labels[1],readout.detail());
        }
        if(doors!=null)updateText(doors,"obd".equals(mode)||"off".equals(mode)?"Không dùng nguồn CAN":VehicleData.doors());
    }
    @SuppressWarnings("deprecation") private void settings(LinearLayout content){
        SharedPreferences prefs=activity.getSharedPreferences("tx8_home",0);String mode=prefs.getString("vehicle_source","auto");
        can=text("",12,theme.secondary);obd=text("",12,theme.secondary);content.addView(can);gap(content,8);content.addView(obd);gap(content,18);
        TextView intro=text("Ở chế độ tự động, app ưu tiên dữ liệu CAN còn hiệu lực theo từng thông số. ELM327 đọc các thông số động cơ mà ECU hỗ trợ.",14,theme.secondary);intro.setLineSpacing(dp(5),1);content.addView(intro);gap(content,18);
        TextView support=text("CAN · MG HS RZC gồm cửa, cốp, áp suất, nhiệt độ, cảnh báo từng lốp và nhiệt độ đặt điều hòa.\nELM327 · vòng tua 010C, nước làm mát 0105, điện áp ECU 0142, nhiên liệu 012F khi ECU công bố.\nWYN · tốc độ hiện tại và giới hạn trong ô cảnh báo.\nCapo đang chờ xác nhận bản tin.",12,theme.secondary);support.setLineSpacing(dp(4),1);content.addView(support);gap(content,18);
        String[] ids={"auto","can","obd","off"},names={"CAN + ELM327 (theo từng thông số)","Chỉ CAN TX8","Chỉ ELM327 Bluetooth SPP","Tắt kết nối nguồn xe"};
        for(int i=0;i<ids.length;i++){final String id=ids[i];fullButton(content,(id.equals(mode)?"✓  ":"")+names[i],()->{prefs.edit().putString("vehicle_source",id).commit();VehicleService.reconnect(activity);dismiss();new VehiclePanel(activity,theme,true).show();});}
        CheckBox reconnect=new CheckBox(activity);reconnect.setText("Tự kết nối lại khi nguồn khả dụng");reconnect.setTextColor(theme.text);reconnect.setChecked(prefs.getBoolean("vehicle_auto_reconnect",true));reconnect.setOnCheckedChangeListener((b,on)->{prefs.edit().putBoolean("vehicle_auto_reconnect",on).apply();VehicleService.reconnect(activity);});content.addView(reconnect);gap(content,16);
        fullButton(content,"Ghép đôi / cài đặt Bluetooth Android",()->{
            if(Build.VERSION.SDK_INT>=31&&activity.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=android.content.pm.PackageManager.PERMISSION_GRANTED){activity.requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},73);return;}
            activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        });
        content.addView(text("BỘ OBD ĐÃ GHÉP ĐÔI",12,theme.secondary));gap(content,12);
        String selected=prefs.getString("obd_device","");fullButton(content,(selected.isEmpty()?"✓  ":"")+"Tự chọn khi chỉ có một bộ OBD phù hợp",()->{prefs.edit().remove("obd_device").commit();VehicleService.reconnect(activity);dismiss();new VehiclePanel(activity,theme,true).show();});
        try{BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();if(adapter==null)content.addView(text("Chưa có Bluetooth Android SPP. Ghép đôi qua ứng dụng điện thoại riêng của màn hình chưa chắc tạo được kết nối SPP cho launcher.",13,theme.secondary));else {List<BluetoothDevice> devices=new ArrayList<>(adapter.getBondedDevices());devices.sort((a,b)->String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName())));for(BluetoothDevice device:devices){String name=device.getName();if(name==null||name.trim().isEmpty())name="Thiết bị Bluetooth";String label=name+(device.getType()==BluetoothDevice.DEVICE_TYPE_LE?" · BLE":"");fullButton(content,(selected.equals(device.getAddress())?"✓  ":"")+label,()->{prefs.edit().putString("obd_device",device.getAddress()).commit();VehicleService.reconnect(activity);dismiss();new VehiclePanel(activity,theme,true).show();});}if(devices.isEmpty())content.addView(text("Chưa có thiết bị đã ghép đôi trong Bluetooth Android.",13,theme.secondary));}}
        catch(SecurityException e){content.addView(text("Cần cho phép Bluetooth để đọc danh sách đã ghép đôi.",13,theme.secondary));}
        gap(content,18);fullButton(content,"Kết nối lại CAN và OBD",()->{VehicleService.reconnect(activity);dismiss();});gap(content,12);
        TextView limits=text("MG Home hỗ trợ hai profile MG HS RZC đã đối chiếu. Các nút điều hòa trên Home hoạt động với MainServer 26.0817 khi có dữ liệu CAN. ELM327 dùng Bluetooth Classic SPP và bốn PID động cơ trên Home. Kết nối lại sau ngủ vẫn cần kiểm tra trên xe thật.",12,theme.secondary);limits.setLineSpacing(dp(5),1);content.addView(limits);
    }
    @Override public void show(){super.show();Window window=getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.65f);window.setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.86f),(int)(activity.getResources().getDisplayMetrics().heightPixels*.84f));}render();handler.post(update);}
}
