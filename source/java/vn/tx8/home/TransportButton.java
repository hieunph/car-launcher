package vn.tx8.home;

import android.content.Context;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Transport glyphs drawn as vectors, with accessible labels. */
public final class TransportButton extends View {
    private final int kind;
    private final ThemePalette theme;
    private final Paint paint = new Paint(3);
    private boolean playing;
    private float pauseFraction;
    private ValueAnimator glyphAnimation;
    public TransportButton(Context context, int kind, ThemePalette theme) {
        super(context); this.kind=kind; this.theme=theme; setFocusable(true);
        setContentDescription(kind==0 ? "Bài trước" : kind==2 ? "Bài tiếp theo" : "Phát nhạc");
        UiMotion.feedback(this, theme, 24, .92f);
    }
    public void setPlaying(boolean value) {
        if (playing == value) return;
        playing=value;
        if (glyphAnimation != null) glyphAnimation.cancel();
        if (!isAttachedToWindow() || !isShown() || !UiMotion.enabled(getContext())) { finishMotion(); return; }
        glyphAnimation=ValueAnimator.ofFloat(pauseFraction,playing?1f:0f);
        glyphAnimation.setDuration(160);
        glyphAnimation.addUpdateListener(animation->{pauseFraction=(float)animation.getAnimatedValue();invalidate();});
        glyphAnimation.start();
    }
    void finishMotion() { if(glyphAnimation!=null){glyphAnimation.cancel();glyphAnimation=null;}pauseFraction=playing?1f:0f;invalidate(); }
    @Override protected void onDetachedFromWindow(){finishMotion();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.save(); canvas.scale(getWidth()/44f,getHeight()/44f);paint.setAlpha(255);
        if(kind==1) { paint.setColor(theme.accent); canvas.drawCircle(22,22,22,paint); paint.setColor(android.graphics.Color.WHITE);
            paint.setAlpha(Math.round(255*pauseFraction));canvas.drawRoundRect(16,14,20,30,1,1,paint);canvas.drawRoundRect(24,14,28,30,1,1,paint);
            paint.setAlpha(Math.round(255*(1-pauseFraction)));Path path=new Path();path.moveTo(18,13);path.lineTo(31,22);path.lineTo(18,31);path.close();canvas.drawPath(path,paint);paint.setAlpha(255);
        } else { paint.setColor(theme.text); if(kind==0) { canvas.translate(44,0);canvas.scale(-1,1); } Path path=new Path();path.moveTo(16,14);path.lineTo(27,22);path.lineTo(16,30);path.close();canvas.drawPath(path,paint);canvas.drawRoundRect(28,14,31,30,1,1,paint); }
        canvas.restore();
    }
}
