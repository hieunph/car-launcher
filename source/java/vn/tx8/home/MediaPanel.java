package vn.tx8.home;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.SeekBar;
import android.os.SystemClock;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import vn.tx8.embed.BridgeConnection;
import java.util.function.Consumer;
import java.util.List;

/** Displays real metadata and transport controls; it does not synthesize playback state. */
public final class MediaPanel extends LinearLayout {
    private final Activity activity;
    private final int accent; private final ThemePalette theme;
    private final String preferredPackage;
    private final MediaSessionManager sessions;
    private final ComponentName listener;
    private MediaController controller;
    private boolean registered;
    private boolean started, seeking, fetching, bridgeReadFailed;
    private long nextBridgePoll;
    private int generation; private ExecutorService bridgeWorker;
    private MediaMetadata bridgeMetadata; private PlaybackState bridgeState; private String bridgePackage;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final SeekBar progress;
    private final TextView elapsed, duration;
    private long durationMs;
    private final Runnable tick = new Runnable() { public void run() { if(started){pollBridge();updateProgress();timer.postDelayed(this,1000);} } };
    private final TextView title, artist, source; private final TransportButton previous, play, next;
    private final LinearLayout controls;
    private final ImageView artwork;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata data) { render(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { refresh(); }
        @Override public void onSessionDestroyed() { refresh(); }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionListener = controllers -> refresh();
    public MediaPanel(Activity activity, ThemePalette theme, String preferredPackage, Consumer<String> openMusic) {
        super(activity); this.activity = activity; this.accent = theme.accent; this.theme = theme; this.preferredPackage = preferredPackage;
        sessions = (MediaSessionManager) activity.getSystemService(Context.MEDIA_SESSION_SERVICE); listener = new ComponentName(activity, MediaAccessService.class);
        setOrientation(VERTICAL); setPadding(dp(18), dp(18), dp(18), dp(14));
        GradientDrawable background = new GradientDrawable(); background.setColor(theme.surface); background.setCornerRadius(dp(24)); background.setStroke(dp(1),theme.border); setBackground(background);
        Runnable openCurrent = () -> openMusic.accept(activePackage());
        LinearLayout track = row(); artwork = new ImageView(activity); artwork.setScaleType(ImageView.ScaleType.CENTER_CROP); GradientDrawable artBg = new GradientDrawable(); artBg.setColor(theme.inset); artBg.setCornerRadius(dp(14)); artwork.setBackground(artBg); artwork.setClipToOutline(true); artwork.setOnClickListener(v -> openCurrent.run()); artwork.setContentDescription("Mở ứng dụng nhạc"); track.addView(artwork, new LayoutParams(dp(56), dp(56)));
        LinearLayout names = new LinearLayout(activity); names.setOrientation(VERTICAL); LayoutParams nameParams = new LayoutParams(0, -2, 1); nameParams.leftMargin = dp(14); track.addView(names, nameParams); names.setOnClickListener(v -> openCurrent.run());
        UiMotion.feedback(artwork,theme,14,.95f);UiMotion.feedback(names,theme,12,.985f);
        title = text("", 18, theme.text); title.setTypeface(Typeface.create("sans-serif-medium", 0)); title.setMaxLines(1); title.setEllipsize(TextUtils.TruncateAt.END); names.addView(title);
        artist = text("", 12, theme.secondary); artist.setMaxLines(1); artist.setEllipsize(TextUtils.TruncateAt.END); LayoutParams artistParams = new LayoutParams(-1, -2); artistParams.topMargin = dp(6); names.addView(artist, artistParams); addView(track);
        LinearLayout timeline=row();elapsed=text("—",10,theme.secondary);duration=text("—",10,theme.secondary);timeline.addView(elapsed,new LayoutParams(dp(40),dp(40)));progress=new SeekBar(activity);progress.setMax(1000);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));progress.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.accent));progress.setContentDescription("Tiến độ phát");timeline.addView(progress,new LayoutParams(0,dp(40),1));duration.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);elapsed.setGravity(Gravity.CENTER_VERTICAL);timeline.addView(duration,new LayoutParams(dp(40),dp(40)));addView(timeline);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){seeking=true;}public void onProgressChanged(SeekBar b,int n,boolean user){if(user)elapsed.setText(time(durationMs*n/1000));}public void onStopTrackingTouch(SeekBar b){if(b.isEnabled()){long position=durationMs*b.getProgress()/1000;if(controller!=null)controller.getTransportControls().seekTo(position);else bridgeTransport(3,position);}seeking=false;}});
        controls = row(); source = text("", 11, theme.secondary); source.setSingleLine(true); source.setEllipsize(TextUtils.TruncateAt.END); controls.addView(source, new LayoutParams(0, -2, 1));
        previous = new TransportButton(activity, 0, theme); play = new TransportButton(activity, 1, theme); next = new TransportButton(activity, 2, theme);
        controls.addView(previous, new LayoutParams(dp(48), dp(48))); LayoutParams playParams = new LayoutParams(dp(48), dp(48)); playParams.setMargins(dp(8), 0, dp(8), 0); controls.addView(play, playParams); controls.addView(next, new LayoutParams(dp(48), dp(48))); addView(controls);
        previous.setOnClickListener(v -> transport(0)); play.setOnClickListener(v -> transport(1)); next.setOnClickListener(v -> transport(2));
        render();
    }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) { TextView t = new TextView(activity); t.setText(value); t.setTextSize(size); t.setTextColor(color); t.setIncludeFontPadding(false); return t; }
    private LinearLayout row() { LinearLayout r = new LinearLayout(activity); r.setOrientation(HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL); return r; }
    private void gap(int h) { addView(new android.view.View(activity), new LayoutParams(1, dp(h))); }
    private boolean hasAccess() { String enabled = Settings.Secure.getString(activity.getContentResolver(), "enabled_notification_listeners"); if (enabled == null) return false; for (String value : enabled.split(":")) if (listener.equals(ComponentName.unflattenFromString(value))) return true; return false; }
    public void start() {
        if(started)return;started=true;bridgeWorker=Executors.newSingleThreadExecutor();timer.post(tick);
        if (hasAccess()) { try { sessions.addOnActiveSessionsChangedListener(sessionListener, listener, new Handler(Looper.getMainLooper())); registered = true; } catch (SecurityException ignored) {} }
        refresh();
    }
    public void stop() { started=false;play.finishMotion();generation++;fetching=false;if(bridgeWorker!=null){bridgeWorker.shutdownNow();bridgeWorker=null;}timer.removeCallbacks(tick); if (registered) { sessions.removeOnActiveSessionsChangedListener(sessionListener); registered = false; } if (controller != null) { controller.unregisterCallback(callback); controller = null; } }
    private boolean musicApp(String p) { return p.equals("com.google.android.youtube") || p.equals(preferredPackage) || p.contains("music") || p.contains("spotify") || p.contains("vlc") || p.contains("poweramp") || p.contains("audioplayer"); }
    private int rank(MediaController c) { PlaybackState state = c.getPlaybackState(); return (state != null && state.getState() == PlaybackState.STATE_PLAYING ? 100 : 0) + (c.getPackageName().equals(preferredPackage) ? 40 : c.getPackageName().equals("com.google.android.apps.youtube.music") ? 30 : 0); }
    private void refresh() {
        MediaController chosen = null;
        if (hasAccess()) try { List<MediaController> active = sessions.getActiveSessions(listener); for (MediaController c : active) if (musicApp(c.getPackageName()) && (chosen == null || rank(c) > rank(chosen))) chosen = c; } catch (SecurityException ignored) {}
        if (controller != null) controller.unregisterCallback(callback); controller = chosen;
        if (controller != null) controller.registerCallback(callback, new Handler(Looper.getMainLooper())); render();
    }
    private String appLabel(String pkg) { try { return activity.getPackageManager().getApplicationLabel(activity.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return "com.google.android.apps.youtube.music".equals(pkg) ? "YouTube Music" : pkg; } }
    private void render() {
        if (title == null) return; boolean canControl=controller!=null||bridgePackage!=null; MediaMetadata metadata = currentMetadata(); PlaybackState state = currentState();
        String song = metadata == null ? null : metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE); if (TextUtils.isEmpty(song) && metadata != null) song = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
        String by = metadata == null ? null : metadata.getString(MediaMetadata.METADATA_KEY_ARTIST); if (TextUtils.isEmpty(by) && metadata != null) by = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        String app=appLabel(activePackage());
        title.setText(TextUtils.isEmpty(song)?app:song);
        artist.setText(TextUtils.isEmpty(song)?"Mở trình phát":TextUtils.isEmpty(by)?app:by);
        Bitmap art = metadata == null ? null : metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART); if (art == null && metadata != null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART); artwork.setImageBitmap(art);
        if (art == null) artwork.setImageDrawable(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint brush = new android.graphics.Paint(3);
            @Override public void draw(android.graphics.Canvas canvas) { canvas.save(); android.graphics.Rect r = getBounds(); canvas.translate(r.left, r.top); canvas.scale(r.width()/64f, r.height()/64f); brush.setColor(theme.secondary); brush.setStyle(android.graphics.Paint.Style.STROKE); brush.setStrokeWidth(2.5f); brush.setStrokeCap(android.graphics.Paint.Cap.ROUND); canvas.drawLine(28, 44, 28, 22, brush); canvas.drawLine(28, 22, 46, 18, brush); canvas.drawLine(46, 18, 46, 39, brush); canvas.drawOval(new android.graphics.RectF(16, 40, 28, 49), brush); canvas.drawOval(new android.graphics.RectF(34, 35, 46, 44), brush); canvas.restore(); }
            @Override public void setAlpha(int alpha) { brush.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { brush.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        long actions = state == null ? 0 : state.getActions(); boolean playing = state != null && state.getState() == PlaybackState.STATE_PLAYING; play.setPlaying(playing); play.setContentDescription(playing ? "Tạm dừng" : "Phát nhạc");
        control(previous,canControl&&(actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0);
        control(next,canControl&&(actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
        control(play,canControl&&(actions&(PlaybackState.ACTION_PLAY_PAUSE|(playing?PlaybackState.ACTION_PAUSE:PlaybackState.ACTION_PLAY)))!=0);
        controls.setVisibility(previous.isEnabled()||play.isEnabled()||next.isEnabled()?VISIBLE:GONE);
        source.setText(app);
        durationMs=metadata==null?0:Math.max(0,metadata.getLong(MediaMetadata.METADATA_KEY_DURATION));
        enabled(progress,canControl&&durationMs>0&&(actions&PlaybackState.ACTION_SEEK_TO)!=0);((android.view.View)progress.getParent()).setVisibility(state!=null&&durationMs>0?VISIBLE:GONE);duration.setText(durationMs>0?time(durationMs):"—");updateProgress();
    }
    private String time(long ms){long seconds=Math.max(0,ms/1000);return seconds>=3600?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60):String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    private void updateProgress(){if(seeking)return;PlaybackState state=currentState();if(state==null){elapsed.setText("—");progress.setProgress(0);return;}long position=state.getPosition();if(state.getState()==PlaybackState.STATE_PLAYING&&state.getLastPositionUpdateTime()>0)position+=(long)((SystemClock.elapsedRealtime()-state.getLastPositionUpdateTime())*state.getPlaybackSpeed());position=Math.max(0,position);if(durationMs>0)position=Math.min(durationMs,position);elapsed.setText(time(position));progress.setProgress(durationMs>0?(int)(position*1000/durationMs):0);}
    private String activePackage(){return controller!=null?controller.getPackageName():bridgePackage!=null?bridgePackage:preferredPackage;}
    private MediaMetadata currentMetadata(){return controller!=null?controller.getMetadata():bridgeMetadata;}
    private PlaybackState currentState(){return controller!=null?controller.getPlaybackState():bridgeState;}
    private void pollBridge(){
        if(!started||controller!=null||fetching||bridgeWorker==null||SystemClock.elapsedRealtime()<nextBridgePoll)return;
        IBinder binder=BridgeConnection.service;
        if(binder==null){if(bridgePackage!=null||bridgeReadFailed){bridgePackage=null;bridgeState=null;bridgeMetadata=null;bridgeReadFailed=false;render();}return;}
        fetching=true;final int version=generation;
        bridgeWorker.execute(()->{Bundle value=null;Parcel data=Parcel.obtain(),reply=Parcel.obtain();try{data.writeInterfaceToken("vn.tx8.home.NavigationBridge.v4");if(!binder.transact(5,data,reply,0))throw new IllegalStateException("Companion chưa cập nhật");reply.readException();value=reply.readBundle(MediaPanel.class.getClassLoader());}catch(Exception error){android.util.Log.w("MGMedia",error.toString());}finally{data.recycle();reply.recycle();}
            final Bundle snapshot=value;timer.post(()->{if(!started||version!=generation)return;fetching=false;bridgeReadFailed=snapshot==null;nextBridgePoll=SystemClock.elapsedRealtime()+(bridgeReadFailed?5000:0);bridgePackage=snapshot==null?null:snapshot.getString("package");bridgeState=null;bridgeMetadata=null;
                if(bridgePackage!=null&&(bridgePackage.equals("com.google.android.youtube")||bridgePackage.equals("com.google.android.apps.youtube.music"))){
                    bridgeMetadata=new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,snapshot.getString("title")).putString(MediaMetadata.METADATA_KEY_ARTIST,snapshot.getString("artist")).putLong(MediaMetadata.METADATA_KEY_DURATION,snapshot.getLong("duration")).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,snapshot.getParcelable("art")).build();
                    bridgeState=new PlaybackState.Builder().setState(snapshot.getInt("state"),snapshot.getLong("position"),snapshot.getFloat("speed"),snapshot.getLong("updated")).setActions(snapshot.getLong("actions")).build();
                }else bridgePackage=null;render();});
        });
    }
    private void bridgeTransport(int action,long position){
        if(bridgePackage==null||bridgeWorker==null||!started)return;final String pkg=bridgePackage;IBinder binder=BridgeConnection.service;if(binder==null)return;
        bridgeWorker.execute(()->{Parcel data=Parcel.obtain(),reply=Parcel.obtain();try{data.writeInterfaceToken("vn.tx8.home.NavigationBridge.v4");data.writeString(pkg);data.writeInt(action);data.writeLong(position);if(!binder.transact(6,data,reply,0))throw new IllegalStateException("Companion chưa cập nhật");reply.readException();}catch(Exception error){android.util.Log.w("MGMedia",error.toString());}finally{data.recycle();reply.recycle();}timer.post(()->pollBridge());});
    }
    private void enabled(android.view.View v, boolean enabled) { v.setEnabled(enabled); v.setAlpha(enabled ? 1f : .35f); }
    private void control(TransportButton button,boolean available){button.setEnabled(available);button.setVisibility(available?VISIBLE:GONE);}
    private void transport(int action) { if (controller == null) {bridgeTransport(action,0);return;} try { MediaController.TransportControls controls = controller.getTransportControls(); if (action == 0) controls.skipToPrevious(); else if (action == 2) controls.skipToNext(); else { PlaybackState state = controller.getPlaybackState(); if (state != null && state.getState() == PlaybackState.STATE_PLAYING) controls.pause(); else controls.play(); } } catch (RuntimeException ignored) { refresh(); } }
}
