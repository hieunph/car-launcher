package vn.tx8.vehicle;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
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
import vn.tx8.wyn.WynData;
import vn.tx8.wyn.WynReading;

/** Vehicle information lives behind the car image; setup stays in launcher Settings. */
public final class VehiclePanel extends Dialog {
    private final Activity activity;private final ThemePalette theme;private final LinearLayout body;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<Metric,TextView[]> cards=new EnumMap<>(Metric.class);
    private TextView can,obd,doors;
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
    private void information(LinearLayout content){
        can=text("",14,theme.secondary);obd=text("",14,theme.secondary);content.addView(can);gap(content,8);content.addView(obd);gap(content,20);
        Metric[] values={Metric.SPEED,Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL,Metric.ADAPTER_VOLTAGE,Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR,Metric.LOAD,Metric.INTAKE,Metric.THROTTLE};
        for(int i=0;i<values.length;i+=2){LinearLayout line=row();for(int j=i;j<Math.min(i+2,values.length);j++){Metric metric=values[j];LinearLayout card=column();card.setPadding(dp(18),dp(16),dp(18),dp(16));card.setBackground(surface(theme.surface,theme.border,16));card.addView(text(metric.title,14,theme.secondary));gap(card,12);TextView value=text("—",26,theme.text);card.addView(value);gap(card,7);TextView source=text("Chưa có dữ liệu",11,theme.secondary);card.addView(source);LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(114),1);if(j==i)size.rightMargin=dp(12);line.addView(card,size);cards.put(metric,new TextView[]{value,source});}if(i==values.length-1)line.addView(new View(activity),new LinearLayout.LayoutParams(0,1,1));content.addView(line);gap(content,12);}
        content.addView(text("Trạng thái cửa · CAN",16,theme.text));gap(content,10);doors=text("",13,theme.secondary);doors.setLineSpacing(dp(4),1);content.addView(doors);gap(content,20);
        TextView note=text("Mỗi số đo ghi rõ nguồn và thời điểm nhận. Dữ liệu quá hạn hoặc mất kết nối được ẩn. Áp suất lốp dùng CAN khi profile tương thích và hộp CAN có phát dữ liệu. ELM327 chuẩn chưa cung cấp áp suất lốp trong bộ PID đang hỗ trợ.\n\nKết nối nguồn trong Cài đặt launcher. Chưa xác nhận phần cứng TX8/MG HS thật.",12,theme.secondary);note.setLineSpacing(dp(5),1);content.addView(note);
    }
    private void updateText(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private void render(){
        if(can==null)return;
        String mode=activity.getSharedPreferences("tx8_home",0).getString("vehicle_source","auto");
        updateText(can,"CAN  ·  "+("off".equals(mode)?"Đã tắt":VehicleData.canStatus));updateText(obd,"OBD / ELM327  ·  "+("off".equals(mode)?"Đã tắt":VehicleData.obdStatus));
        for(Map.Entry<Metric,TextView[]> entry:cards.entrySet()){
            Metric metric=entry.getKey();TextView[] labels=entry.getValue();
            if(metric==Metric.SPEED){WynReading wyn=WynData.STORE.get();updateText(labels[0],wyn==null||wyn.speedKmh==null?"—":wyn.speedKmh+" km/h");updateText(labels[1],wyn==null||wyn.speedKmh==null?"Chưa có dữ liệu WYN":"Theo hiển thị WYN");continue;}
            MetricReadout readout=VehicleData.readout(metric,mode);PressureUnit unit=PressureUnit.from(activity.getSharedPreferences("tx8_home",0).getString("tire_unit","kpa"));updateText(labels[0],metric.name().startsWith("TIRE_")?unit.value(readout.snapshot.reading==null?null:readout.snapshot.reading.value):readout.value());updateText(labels[1],readout.detail());
        }
        if(doors!=null)updateText(doors,"obd".equals(mode)||"off".equals(mode)?"Không dùng nguồn CAN":VehicleData.doors());
    }
    @SuppressWarnings("deprecation") private void settings(LinearLayout content){
        SharedPreferences prefs=activity.getSharedPreferences("tx8_home",0);String mode=prefs.getString("vehicle_source","auto");
        can=text("",12,theme.secondary);obd=text("",12,theme.secondary);content.addView(can);gap(content,8);content.addView(obd);gap(content,18);
        TextView intro=text("Tự động ưu tiên CAN có dữ liệu hợp lệ, dùng OBD cho thông số còn thiếu. Ghép đôi ELM327 Bluetooth thường (SPP) một lần trong Android trước khi tự kết nối.",14,theme.secondary);intro.setLineSpacing(dp(5),1);content.addView(intro);gap(content,18);
        TextView support=text("Bộ đọc CAN hiện hỗ trợ cửa và áp suất lốp. Các thông số động cơ trên Home hiện cần ELM327; phần CAN sẽ bổ sung khi xác nhận được firmware từ xe.",12,theme.secondary);support.setLineSpacing(dp(4),1);content.addView(support);gap(content,18);
        String[] ids={"auto","can","obd","off"},names={"Tự động: CAN + OBD","Chỉ CAN TX8","Chỉ OBD Bluetooth","Tắt kết nối nguồn xe"};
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
        TextView limits=text("CAN tự đọc profile MG HS RZC khi firmware cung cấp dịch vụ tương thích. Không gửi lệnh điều khiển xe. OBD dùng các PID mà ECU công bố; BLE chưa được tích hợp. Kết nối tạm dừng khi màn hình tắt và tự thử lại khi bật. Chưa có thử nghiệm phần cứng thật.",12,theme.secondary);limits.setLineSpacing(dp(5),1);content.addView(limits);
    }
    @Override public void show(){super.show();Window window=getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.65f);window.setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.86f),(int)(activity.getResources().getDisplayMetrics().heightPixels*.84f));}render();handler.post(update);}
}
