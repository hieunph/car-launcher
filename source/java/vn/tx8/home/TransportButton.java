package vn.tx8.home;

import android.content.Context;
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
    public TransportButton(Context context, int kind, ThemePalette theme) {
        super(context); this.kind=kind; this.theme=theme; setFocusable(true);
        setContentDescription(kind==0 ? "Bài trước" : kind==2 ? "Bài tiếp theo" : "Phát nhạc");
    }
    public void setPlaying(boolean value) { playing=value; invalidate(); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.save(); canvas.scale(getWidth()/44f,getHeight()/44f);
        if(kind==1) { paint.setColor(theme.accent); canvas.drawCircle(22,22,22,paint); paint.setColor(android.graphics.Color.WHITE);
            if(playing) { canvas.drawRoundRect(16,14,20,30,1,1,paint); canvas.drawRoundRect(24,14,28,30,1,1,paint); }
            else { Path path=new Path(); path.moveTo(18,13);path.lineTo(31,22);path.lineTo(18,31);path.close();canvas.drawPath(path,paint); }
        } else { paint.setColor(theme.text); if(kind==0) { canvas.translate(44,0);canvas.scale(-1,1); } Path path=new Path();path.moveTo(16,14);path.lineTo(27,22);path.lineTo(16,30);path.close();canvas.drawPath(path,paint);canvas.drawRoundRect(28,14,31,30,1,1,paint); }
        canvas.restore();
    }
}
