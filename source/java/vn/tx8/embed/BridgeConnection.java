package vn.tx8.embed;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.concurrent.CopyOnWriteArrayList;
public final class BridgeConnection extends ContentProvider {
    public static volatile IBinder service;
    public static final CopyOnWriteArrayList<Runnable> listeners=new CopyOnWriteArrayList<>();
    public boolean onCreate(){return true;}
    public Bundle call(String method,String arg,Bundle extras){
        if(Binder.getCallingUid()!=2000)throw new SecurityException("ADB shell only");
        if(!"attach".equals(method)||extras==null)throw new IllegalArgumentException("Unsupported call");
        IBinder next=extras.getBinder("service");if(next==null)throw new IllegalArgumentException("Missing companion");
        if(extras.getInt("protocol",0)!=4)throw new IllegalArgumentException("Companion protocol 4 required");
        if(next.equals(service)){Bundle ready=new Bundle();ready.putBoolean("attached",true);return ready;}
        service=next;try{next.linkToDeath(()->{if(service==next){service=null;notifyListeners();}},0);}catch(RemoteException error){service=null;}
        notifyListeners();Bundle result=new Bundle();result.putBoolean("attached",service!=null);return result;
    }
    private static void notifyListeners(){new Handler(Looper.getMainLooper()).post(()->{for(Runnable callback:listeners)callback.run();});}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public String getType(Uri u){return null;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
