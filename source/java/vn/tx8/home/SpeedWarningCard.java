package vn.tx8.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.os.*;
import vn.tx8.wyn.*;

/** Displays short-lived observations from the official WYN bubble; missing data stays unknown. */
public final class SpeedWarningCard extends LinearLayout {
    private final ThemePalette theme;
    private final TextView currentSpeed,status,detail,nextTitle,distance;
    private final LimitSign sign;
    private final LinearLayout nextSection;
    private final View nextDivider;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,1000);}};
    public SpeedWarningCard(Context context,ThemePalette theme,Runnable details){
        super(context);this.theme=theme;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(18),dp(12),dp(18),dp(12));
        GradientDrawable background=new GradientDrawable();background.setColor(theme.surface);background.setCornerRadius(dp(22));background.setStroke(dp(1),theme.border);setBackground(background);
        LinearLayout current=new LinearLayout(context);current.setOrientation(VERTICAL);addView(current,new LayoutParams(0,-2,1));
        TextView currentTitle=text("TỐC ĐỘ HIỆN TẠI",10,theme.secondary);currentTitle.setLetterSpacing(.07f);current.addView(currentTitle);
        LinearLayout currentRow=new LinearLayout(context);currentRow.setGravity(Gravity.BOTTOM);currentRow.setPadding(0,dp(5),0,0);currentSpeed=text("—",40,theme.text);currentSpeed.setFontFeatureSettings("tnum");currentSpeed.setTypeface(Typeface.create("sans-serif-medium",0));currentRow.addView(currentSpeed);TextView speedUnit=text("km/h",13,theme.secondary);speedUnit.setPadding(dp(8),0,0,dp(6));currentRow.addView(speedUnit);current.addView(currentRow);
        addDivider(context);
        sign=new LimitSign(context,theme);addView(sign,new LayoutParams(dp(56),dp(56)));
        LinearLayout labels=new LinearLayout(context);labels.setOrientation(VERTICAL);LayoutParams labelSize=new LayoutParams(0,-2,1.35f);labelSize.leftMargin=dp(12);addView(labels,labelSize);
        TextView title=text("GIỚI HẠN TỐC ĐỘ",10,theme.secondary);title.setLetterSpacing(.07f);labels.addView(title);
        status=text("— km/h",24,theme.text);status.setFontFeatureSettings("tnum");status.setTypeface(Typeface.create("sans-serif-medium",0));status.setPadding(0,dp(6),0,dp(5));status.setSingleLine();status.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(status);
        detail=text("",11,theme.secondary);detail.setSingleLine();detail.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(detail);
        nextDivider=addDivider(context);
        nextSection=new LinearLayout(context);nextSection.setOrientation(VERTICAL);nextSection.setGravity(Gravity.RIGHT);nextTitle=text("BIỂN BÁO TIẾP THEO",9,theme.secondary);nextTitle.setSingleLine();nextTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);nextSection.addView(nextTitle);distance=text("— m",21,theme.text);distance.setGravity(Gravity.RIGHT);distance.setPadding(0,dp(7),0,0);nextSection.addView(distance);addView(nextSection,new LayoutParams(dp(120),-2));
        setOnClickListener(v->details.run());UiMotion.feedback(this,theme,22,.995f);render();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private View addDivider(Context context){View divider=new View(context);divider.setBackgroundColor(theme.border);LayoutParams size=new LayoutParams(dp(1),dp(46));size.setMargins(dp(16),0,dp(16),0);addView(divider,size);return divider;}
    private TextView text(String s,int size,int color){TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);return v;}
    private void update(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private void render(){
        WynReading reading=WynData.STORE.get();boolean installed=WynIntegration.installed(getContext());
        sign.setLimit(reading==null?null:reading.limitKmh);
        boolean overspeed=reading!=null&&reading.overspeed();int warningColor=Color.rgb(222,61,72);
        update(currentSpeed,reading==null||reading.speedKmh==null?"—":reading.speedKmh.toString());currentSpeed.setTextColor(overspeed?warningColor:theme.text);
        update(status,reading==null||reading.limitKmh==null?"— km/h":reading.limitKmh+" km/h");
        update(detail,reading==null?(installed?(WynData.readerConnected?WynData.readerStatus:"Chạm để kết nối WYN"):"Cài WYN để cảnh báo"):(overspeed?"Vượt "+(reading.speedKmh-reading.limitKmh)+" km/h · WYN":"Theo hiển thị WYN"));detail.setTextColor(overspeed?warningColor:theme.secondary);
        update(nextTitle,reading==null||reading.nextSign.isEmpty()?"BIỂN BÁO TIẾP THEO":reading.nextSign);
        update(distance,reading==null||reading.distanceMeters==null?"— m":reading.distanceMeters+" m");
        boolean upcoming=reading!=null&&(!reading.nextSign.isEmpty()||reading.distanceMeters!=null);nextSection.setVisibility(upcoming?VISIBLE:GONE);nextDivider.setVisibility(upcoming?VISIBLE:GONE);
        setContentDescription("Cảnh báo WYN. Tốc độ hiện tại: "+currentSpeed.getText()+" km/h. Giới hạn tốc độ: "+status.getText()+". "+detail.getText()+(upcoming?". "+nextTitle.getText()+". "+distance.getText():""));
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onDetachedFromWindow(){handler.removeCallbacks(tick);super.onDetachedFromWindow();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(handler!=null){handler.removeCallbacks(tick);if(visibility==VISIBLE&&isAttachedToWindow())handler.post(tick);}}
    private static final class LimitSign extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ThemePalette theme;
        private Integer limit;
        LimitSign(Context c,ThemePalette theme){super(c);this.theme=theme;setContentDescription("Giới hạn tốc độ chưa có dữ liệu");}
        void setLimit(Integer value){if(java.util.Objects.equals(limit,value))return;limit=value;setContentDescription(value==null?"Chưa có giới hạn tốc độ":"Giới hạn theo WYN "+value+" km/h");invalidate();}
        protected void onDraw(Canvas canvas){float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-2;paint.setStyle(Paint.Style.FILL);paint.setColor(limit==null?theme.inset:Color.WHITE);canvas.drawCircle(cx,cy,r,paint);paint.setColor(limit==null?theme.secondary:Color.rgb(222,61,72));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r*.1f);canvas.drawCircle(cx,cy,r*.91f,paint);paint.setStyle(Paint.Style.FILL);paint.setColor(limit==null?theme.text:Color.rgb(32,37,43));paint.setTypeface(Typeface.create("sans-serif-medium",0));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(r*(limit!=null&&limit>=100?.85f:.98f));Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText(limit==null?"—":limit.toString(),cx,cy-(fm.ascent+fm.descent)/2,paint);}
    }
}
