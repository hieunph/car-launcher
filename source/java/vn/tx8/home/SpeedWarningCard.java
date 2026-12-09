package vn.tx8.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** Launcher-owned UI only. WYN data integration is deliberately deferred. */
public final class SpeedWarningCard extends LinearLayout {
    public SpeedWarningCard(Context context,ThemePalette theme,Runnable details){
        super(context);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(18),dp(12),dp(18),dp(12));
        GradientDrawable background=new GradientDrawable();background.setColor(theme.surface);background.setCornerRadius(dp(22));setBackground(background);
        addView(new LimitSign(context),new LayoutParams(dp(60),dp(60)));
        LinearLayout labels=new LinearLayout(context);labels.setOrientation(VERTICAL);LayoutParams labelSize=new LayoutParams(0,-2,1);labelSize.leftMargin=dp(16);addView(labels,labelSize);
        TextView title=text("CẢNH BÁO TỐC ĐỘ",10,theme.secondary);title.setLetterSpacing(.1f);labels.addView(title);
        TextView status=text("Chưa kết nối WYN",17,theme.text);status.setTypeface(Typeface.create("sans-serif-medium",0));status.setPadding(0,dp(6),0,dp(5));labels.addView(status);
        labels.addView(text("Giới hạn tốc độ và biển báo",11,theme.secondary));
        LinearLayout next=new LinearLayout(context);next.setOrientation(VERTICAL);next.setGravity(Gravity.RIGHT);next.addView(text("BIỂN BÁO TIẾP THEO",9,theme.secondary));TextView distance=text("— m",21,theme.text);distance.setGravity(Gravity.RIGHT);distance.setPadding(0,dp(7),0,0);next.addView(distance);addView(next,new LayoutParams(-2,-2));
        setContentDescription("Cảnh báo tốc độ WYN, chưa kết nối dữ liệu");setOnClickListener(v->details.run());setFocusable(true);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);return v;}
    private static final class LimitSign extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        LimitSign(Context c){super(c);setContentDescription("Giới hạn tốc độ chưa có dữ liệu");}
        protected void onDraw(Canvas canvas){float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-2;paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);canvas.drawCircle(cx,cy,r,paint);paint.setColor(Color.rgb(222,61,72));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r*.14f);canvas.drawCircle(cx,cy,r*.91f,paint);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(32,37,43));paint.setTypeface(Typeface.create("sans-serif-medium",0));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(r*.98f);Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText("—",cx,cy-(fm.ascent+fm.descent)/2,paint);}
    }
}
