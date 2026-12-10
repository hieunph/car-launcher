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

/** Prioritized vehicle telemetry using the configured fresh CAN/OBD source. */
public final class VehicleSummary extends FrameLayout {
    private final ThemePalette theme;
    private final TextView[] values=new TextView[4],sources=new TextView[4];
    private final Metric[] metrics={Metric.RPM,Metric.COOLANT,Metric.VOLTAGE,Metric.FUEL};
    private final String[] names={"Vòng tua","Nước mát","Điện áp ECU","Nhiên liệu"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean running;
    private final Runnable tick=new Runnable(){public void run(){if(running){render();handler.postDelayed(this,1000);}}};
    public VehicleSummary(Context context,ThemePalette theme,Runnable detail){
        super(context);this.theme=theme;
        GradientDrawable panel=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{theme.surface,theme.inset});panel.setCornerRadius(dp(24));panel.setStroke(dp(1),theme.border);setBackground(panel);
        TextView subtitle=label("XE CỦA BẠN",10,theme.secondary);subtitle.setLetterSpacing(.12f);LayoutParams subtitleSize=new LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);subtitleSize.setMargins(dp(18),dp(18),0,0);addView(subtitle,subtitleSize);
        TextView explore=label("Khám phá 360°  ↗",11,theme.text);explore.setTypeface(Typeface.create("sans-serif-medium",0));LayoutParams exploreSize=new LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);exploreSize.setMargins(0,dp(17),dp(18),0);addView(explore,exploreSize);
        VehicleArt car=new VehicleArt(context);LayoutParams art=new LayoutParams(-1,-1);art.setMargins(-dp(2),dp(42),-dp(2),dp(116));addView(car,art);
        LinearLayout footer=new LinearLayout(context);footer.setOrientation(LinearLayout.VERTICAL);
        TextView heading=label("THÔNG SỐ ƯU TIÊN",10,theme.secondary);heading.setLetterSpacing(.05f);heading.setPadding(dp(2),0,0,dp(10));footer.addView(heading);
        LinearLayout line=new LinearLayout(context);
        for(int i=0;i<4;i++){
            LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);card.setGravity(Gravity.CENTER);card.setPadding(dp(3),dp(9),dp(3),dp(9));GradientDrawable bg=new GradientDrawable();bg.setColor(theme.surface);bg.setCornerRadius(dp(12));card.setBackground(bg);
            TextView name=label(names[i],11,theme.secondary);name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);card.addView(name);TextView value=label("—",20,theme.text);value.setFontFeatureSettings("tnum");value.setGravity(Gravity.CENTER);value.setPadding(0,dp(5),0,0);card.addView(value);values[i]=value;TextView source=label(metrics[i].unit,9,theme.secondary);source.setSingleLine();source.setEllipsize(android.text.TextUtils.TruncateAt.END);source.setGravity(Gravity.CENTER);source.setPadding(0,dp(5),0,0);card.addView(source);sources[i]=source;card.setContentDescription(metrics[i].title+": chưa có dữ liệu");
            card.setOnClickListener(v->detail.run());UiMotion.feedback(card,theme,14,.975f);
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);if(i<3)size.rightMargin=dp(6);line.addView(card,size);
        }
        footer.addView(line);LayoutParams footerSize=new LayoutParams(-1,-2,Gravity.BOTTOM);footerSize.setMargins(dp(16),0,dp(16),dp(16));addView(footer,footerSize);
        setContentDescription("Thông tin xe: vòng tua, nhiệt độ nước làm mát, điện áp ECU và nhiên liệu");setOnClickListener(v->detail.run());UiMotion.feedback(this,theme,24,.995f);render();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);return v;}
    private void render(){
        String mode=getContext().getSharedPreferences("tx8_home",0).getString("vehicle_source","auto");
        for(int i=0;i<metrics.length;i++){MetricReadout readout=VehicleData.readout(metrics[i],mode);values[i].setText(readout.number(false));sources[i].setText(readout.compact());((View)values[i].getParent()).setContentDescription(metrics[i].title+": "+readout.value()+". "+readout.detail());}
    }
    public void start(){if(running)return;running=true;handler.post(tick);}
    public void stop(){running=false;handler.removeCallbacks(tick);}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
}
