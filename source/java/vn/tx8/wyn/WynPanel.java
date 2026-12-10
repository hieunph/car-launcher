package vn.tx8.wyn;

import android.app.*;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import vn.tx8.home.ThemePalette;
import vn.tx8.home.UiMotion;

/** User-controlled setup and live status of the scoped WYN bubble reader. */
public final class WynPanel extends Dialog {
    private final Activity activity;
    private final ThemePalette theme;
    private final TextView status,limit,speed,distance;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){if(isShowing()){render();handler.postDelayed(this,1000);}}};
    public WynPanel(Activity activity,ThemePalette theme){
        super(activity);this.activity=activity;this.theme=theme;requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=column();body.setPadding(dp(28),dp(24),dp(28),dp(22));body.setBackground(surface(theme.background,theme.border,24));
        LinearLayout header=row();TextView title=text("Kết nối cảnh báo WYN",24,theme.text);title.setTypeface(Typeface.create("sans-serif-medium",0));header.addView(title,new LinearLayout.LayoutParams(0,-2,1));header.addView(button("Đóng",()->dismiss()),new LinearLayout.LayoutParams(dp(80),dp(48)));body.addView(header);gap(body,16);
        ScrollView scroll=new ScrollView(activity);LinearLayout content=column();scroll.addView(content);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        status=text("",14,theme.secondary);status.setLineSpacing(dp(4),1);content.addView(status);gap(content,16);
        LinearLayout cards=row();limit=metric(cards,"Giới hạn","— km/h");speed=metric(cards,"Tốc độ WYN","— km/h");distance=metric(cards,"Biển tiếp theo","— m");content.addView(cards);gap(content,18);
        fullButton(content,"Mở WYN để bật bong bóng",()->{dismiss();WynIntegration.open(activity);});
        fullButton(content,"Kết nối dữ liệu vào ô Home",()->explainReader());
        fullButton(content,"Tắt đọc dữ liệu WYN",()->{activity.getSharedPreferences("tx8_home",0).edit().putBoolean("wyn_reader_enabled",false).apply();WynData.STORE.clear();WynData.readerStatus="Đã tắt đọc WYN";render();});
        TextView note=text("Trong WYN: Điều chỉnh > Bong bóng cảnh báo > Tự động popup. Cho phép WYN hiển thị trên ứng dụng khác và truy cập vị trí theo lựa chọn của bạn. Bản đã hỗ trợ: WYN 2.4.0, bong bóng Nhỏ. Giữ bong bóng đang hiển thị khi quay lại Home.\n\nÔ Home phản ánh số WYN đang hiển thị. Chưa có nhãn biển kế tiếp sẽ hiện —. Trạng thái GPS do WYN quản lý. Quảng cáo và quyền sử dụng tính năng vẫn do WYN quản lý.",13,theme.secondary);note.setLineSpacing(dp(5),1);content.addView(note);gap(content,16);
        fullButton(content,"Quyền và cài đặt ứng dụng WYN",()->{dismiss();if(WynIntegration.installed(activity))WynIntegration.permissions(activity);else WynIntegration.store(activity);});
        fullButton(content,"Cài / cập nhật WYN từ Google Play",()->{dismiss();WynIntegration.store(activity);});
        setContentView(body);Window window=getWindow();if(window!=null)window.setWindowAnimations(UiMotion.enabled(activity)?activity.getResources().getIdentifier("PanelMotion","style",activity.getPackageName()):0);
    }
    private void explainReader(){
        new AlertDialog.Builder(activity).setTitle("Đọc bong bóng WYN").setMessage("MG Home chỉ đọc nhãn tốc độ và biển báo trên bong bóng của WYN chính thức. Không đọc màn hình tài khoản, không chụp ảnh và không bấm thay bạn. Dữ liệu chỉ giữ tạm trên máy.\n\nTrong Trợ năng Android, chọn “MG Home — kết nối WYN” để bật. Sau đó mở WYN > Điều chỉnh và bật bong bóng cảnh báo. Chỉ dữ liệu đọc rõ được từ WYN mới hiện trên Home.").setPositiveButton("Mở cài đặt",(d,n)->{activity.getSharedPreferences("tx8_home",0).edit().putBoolean("wyn_reader_enabled",true).apply();dismiss();activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}).setNegativeButton("Đóng",null).show();
    }
    private int dp(float n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private LinearLayout row(){LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.HORIZONTAL);view.setGravity(Gravity.CENTER_VERTICAL);return view;}
    private TextView text(String value,int size,int color){TextView view=new TextView(activity);view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setIncludeFontPadding(false);return view;}
    private GradientDrawable surface(int fill,int border,int radius){GradientDrawable bg=new GradientDrawable();bg.setColor(fill);bg.setCornerRadius(dp(radius));bg.setStroke(dp(1),border);return bg;}
    private void gap(LinearLayout parent,int n){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView button(String label,Runnable action){TextView view=text(label,14,theme.text);view.setGravity(Gravity.CENTER);view.setBackground(surface(theme.surface,theme.border,14));view.setOnClickListener(v->action.run());UiMotion.feedback(view,theme,14,.985f);return view;}
    private void fullButton(LinearLayout parent,String label,Runnable action){parent.addView(button(label,action),new LinearLayout.LayoutParams(-1,dp(48)));gap(parent,10);}
    private TextView metric(LinearLayout parent,String name,String initial){LinearLayout card=column();card.setPadding(dp(16),dp(16),dp(16),dp(16));card.setBackground(surface(theme.surface,theme.border,16));card.addView(text(name,12,theme.secondary));gap(card,10);TextView value=text(initial,25,theme.text);card.addView(value);LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);if(parent.getChildCount()>0)size.leftMargin=dp(10);parent.addView(card,size);return value;}
    private void update(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private void render(){
        WynReading reading=WynData.STORE.get();update(status,WynIntegration.installed(activity)?"WYN "+WynIntegration.version(activity)+" · "+(WynData.readerConnected?WynData.readerStatus:"Chưa bật dịch vụ kết nối WYN"):"Chưa cài WYN. Cài từ Google Play để sử dụng.");
        update(limit,reading==null||reading.limitKmh==null?"— km/h":reading.limitKmh+" km/h");update(speed,reading==null||reading.speedKmh==null?"— km/h":reading.speedKmh+" km/h");update(distance,reading==null||reading.distanceMeters==null?"— m":reading.distanceMeters+" m");
    }
    @Override public void show(){super.show();Window window=getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.6f);window.setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.86f),(int)(activity.getResources().getDisplayMetrics().heightPixels*.86f));}render();handler.post(tick);}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);handler.removeCallbacks(tick);if(focused&&isShowing())handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
}
