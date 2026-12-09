package vn.tx8.home;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import vn.tx8.vehicle.VehicleData;
import vn.tx8.vehicle.core.*;

/** Live Home summary. Uses the same source/freshness rules as the detailed vehicle panel. */
public final class VehicleSummary extends FrameLayout {
    private final ThemePalette theme;
    private final TextView speed,speedSource;
    private final TextView[] pressures=new TextView[4];
    private final Metric[] tires={Metric.TIRE_FL,Metric.TIRE_FR,Metric.TIRE_RL,Metric.TIRE_RR};
    private final String[] names={"Trước trái","Trước phải","Sau trái","Sau phải"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean running;
    private final Runnable tick=new Runnable(){public void run(){if(running){render();handler.postDelayed(this,1000);}}};
    public VehicleSummary(Context context,ThemePalette theme,Runnable detail){
        super(context);this.theme=theme;
        VehicleArt car=new VehicleArt(context);LayoutParams art=new LayoutParams(-1,-1);art.setMargins(-dp(12),dp(38),-dp(12),dp(76));addView(car,art);
        LinearLayout badge=new LinearLayout(context);badge.setOrientation(LinearLayout.VERTICAL);badge.setGravity(Gravity.RIGHT);badge.setPadding(dp(12),0,dp(12),0);
        LinearLayout valueRow=new LinearLayout(context);valueRow.setGravity(Gravity.BOTTOM);speed=label("—",34,theme.text);speed.setTypeface(Typeface.create("sans-serif-medium",0));valueRow.addView(speed);TextView unit=label("  km/h",12,theme.secondary);unit.setPadding(0,0,0,dp(5));valueRow.addView(unit);badge.addView(valueRow);speedSource=label("Tốc độ · chờ dữ liệu xe",10,theme.secondary);badge.addView(speedSource);
        LayoutParams badgeSize=new LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);badgeSize.setMargins(0,0,dp(10),0);addView(badge,badgeSize);
        LinearLayout footer=new LinearLayout(context);footer.setOrientation(LinearLayout.VERTICAL);
        TextView heading=label("ÁP SUẤT LỐP  ·  kPa",10,theme.secondary);heading.setPadding(dp(10),0,0,dp(8));footer.addView(heading);
        LinearLayout line=new LinearLayout(context);
        for(int i=0;i<4;i++){
            LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);card.setGravity(Gravity.CENTER);card.setPadding(dp(3),dp(7),dp(3),dp(7));GradientDrawable bg=new GradientDrawable();bg.setColor(theme.surface);bg.setCornerRadius(dp(12));card.setBackground(bg);
            TextView name=label(names[i],10,theme.secondary);name.setGravity(Gravity.CENTER);card.addView(name);TextView pressure=label("—",19,theme.text);pressure.setGravity(Gravity.CENTER);pressure.setPadding(0,dp(4),0,0);card.addView(pressure);pressures[i]=pressure;final int index=i;card.setContentDescription(names[index]+": chưa có dữ liệu áp suất lốp");
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);if(i<3)size.rightMargin=dp(6);line.addView(card,size);
        }
        footer.addView(line);LayoutParams footerSize=new LayoutParams(-1,-2,Gravity.BOTTOM);footerSize.setMargins(dp(4),0,dp(4),dp(8));addView(footer,footerSize);
        setContentDescription("Thông tin xe, tốc độ và áp suất bốn lốp");setOnClickListener(v->detail.run());render();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);return v;}
    private void render(){
        String mode=getContext().getSharedPreferences("tx8_home",0).getString("vehicle_source","auto");
        TelemetryStore.Reading current=VehicleData.STORE.get(Metric.SPEED,mode);speed.setText(current==null?"—":String.format(Locale.ROOT,"%.0f",current.value));speedSource.setText(current==null?"Tốc độ · chờ dữ liệu xe":"Tốc độ · "+current.source.name());
        for(int i=0;i<4;i++){TelemetryStore.Reading p=VehicleData.STORE.get(tires[i],mode);pressures[i].setText(p==null?"—":String.format(Locale.ROOT,"%.0f",p.value));((View)pressures[i].getParent()).setContentDescription(names[i]+(p==null?": chưa có dữ liệu áp suất lốp":": "+String.format(Locale.ROOT,"%.0f",p.value)+" kPa, nguồn "+p.source.name()));}
    }
    public void start(){if(running)return;running=true;handler.post(tick);}
    public void stop(){running=false;handler.removeCallbacks(tick);}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
}
