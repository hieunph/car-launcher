package vn.tx8.bridge;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import java.util.List;

/** Uses the existing shell media capability; exposes only YouTube and YouTube Music. */
final class BridgeMedia {
    private static MediaSessionManager manager;
    static void initialize() throws Exception { manager(); }
    private static MediaSessionManager manager() throws Exception {
        if(manager==null){
            Class<?> threadType=Class.forName("android.app.ActivityThread");
            Object thread=threadType.getMethod("systemMain").invoke(null);
            Context system=(Context)threadType.getMethod("getSystemContext").invoke(thread);
            Context shell=system.createPackageContext("com.android.shell",0);
            manager=(MediaSessionManager)shell.getSystemService(Context.MEDIA_SESSION_SERVICE);
        }
        return manager;
    }
    private static boolean allowed(String p){return "com.google.android.youtube".equals(p)||"com.google.android.apps.youtube.music".equals(p);}
    private static List<MediaController> sessions() throws Exception {return manager().getActiveSessions(null);}
    private static int rank(MediaController c){PlaybackState s=c.getPlaybackState();if(s==null)return 0;return s.getState()==PlaybackState.STATE_PLAYING?100:s.getState()==PlaybackState.STATE_BUFFERING?80:s.getState()==PlaybackState.STATE_PAUSED?60:10;}
    static Bundle snapshot() throws Exception {
        MediaController chosen=null;
        for(MediaController c:sessions())if(allowed(c.getPackageName())&&(chosen==null||rank(c)>rank(chosen)||(rank(c)==rank(chosen)&&updated(c)>updated(chosen))))chosen=c;
        Bundle out=new Bundle();if(chosen==null)return out;
        out.putString("package",chosen.getPackageName());MediaMetadata m=chosen.getMetadata();PlaybackState s=chosen.getPlaybackState();
        if(m!=null){String title=m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);if(title==null||title.isEmpty())title=m.getString(MediaMetadata.METADATA_KEY_TITLE);out.putString("title",title);out.putString("artist",m.getString(MediaMetadata.METADATA_KEY_ARTIST));out.putLong("duration",m.getLong(MediaMetadata.METADATA_KEY_DURATION));
            Bitmap art=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_ART);if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            if(art!=null&&!art.isRecycled()){float factor=Math.min(1f,128f/Math.max(art.getWidth(),art.getHeight()));out.putParcelable("art",Bitmap.createScaledBitmap(art,Math.max(1,Math.round(art.getWidth()*factor)),Math.max(1,Math.round(art.getHeight()*factor)),true));}
        }
        if(s!=null){out.putInt("state",s.getState());out.putLong("position",s.getPosition());out.putFloat("speed",s.getPlaybackSpeed());out.putLong("updated",s.getLastPositionUpdateTime());out.putLong("actions",s.getActions());}
        return out;
    }
    private static long updated(MediaController c){PlaybackState s=c.getPlaybackState();return s==null?0:s.getLastPositionUpdateTime();}
    static void transport(String target,int action,long position) throws Exception {
        if(!allowed(target)||action<0||action>3)throw new SecurityException("Media command not allowed");
        MediaController chosen=null;for(MediaController c:sessions())if(target.equals(c.getPackageName())&&(chosen==null||rank(c)>rank(chosen)))chosen=c;
        if(chosen==null)throw new IllegalStateException("Media session unavailable");PlaybackState state=chosen.getPlaybackState();long actions=state==null?0:state.getActions();MediaController.TransportControls t=chosen.getTransportControls();
        if(action==0){require(actions,PlaybackState.ACTION_SKIP_TO_PREVIOUS);t.skipToPrevious();}
        else if(action==2){require(actions,PlaybackState.ACTION_SKIP_TO_NEXT);t.skipToNext();}
        else if(action==3){require(actions,PlaybackState.ACTION_SEEK_TO);MediaMetadata m=chosen.getMetadata();long duration=m==null?0:m.getLong(MediaMetadata.METADATA_KEY_DURATION);if(position<0||duration<=0||position>duration)throw new IllegalArgumentException("Invalid seek position");t.seekTo(position);}
        else if(state!=null&&state.getState()==PlaybackState.STATE_PLAYING){require(actions,PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE);t.pause();}
        else {require(actions,PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PLAY_PAUSE);t.play();}
    }
    private static void require(long available,long expected){if((available&expected)==0)throw new IllegalStateException("Player does not support this action");}
}
