package vn.tx8.bridge;

import android.os.*;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.io.*;
import java.lang.reflect.*;

/** A scoped ADB companion: four navigation/media packages, one client UID, its own secondary displays only. */
public final class NavigationBridge {
    private static final String CLIENT="vn.tx8.waze.preview";
    private static int allowedUid;
    private static volatile int activeDisplay=-1;
    private static Object inputManager;
    private static Method inject,setDisplay;
    private static Handler handler;
    private static IBinder endpoint,providerBinder;
    private static final Object lock=new Object();
    private static boolean readyPrinted;
    public static void main(String[] args)throws Exception{
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Use ADB shell UID2000; root is not required");
        allowedUid=Integer.parseInt(args[0]);if(allowedUid<10000||allowedUid>=100000)throw new SecurityException("Invalid client UID");
        Class<?> input=Class.forName("android.hardware.input.InputManager");inputManager=input.getMethod("getInstance").invoke(null);
        inject=input.getMethod("injectInputEvent",InputEvent.class,int.class);setDisplay=InputEvent.class.getMethod("setDisplayId",int.class);
        Looper.prepareMainLooper();handler=new Handler(Looper.getMainLooper());
        try{BridgeMedia.initialize();}catch(Exception error){error.printStackTrace(System.err);}
        endpoint=new Binder(){
            @Override protected boolean onTransact(int command,Parcel data,Parcel reply,int flags)throws RemoteException{
                if(Binder.getCallingUid()!=allowedUid)throw new SecurityException("MG Home UID only");
                data.enforceInterface("vn.tx8.home.NavigationBridge.v4");long identity=Binder.clearCallingIdentity();
                try{synchronized(lock){
                    String result="OK";
                    if(command==1)result="4";
                    else if(command==2){int id=data.readInt();String target=data.readString();if(!isMap(target))throw new SecurityException("Application not allowed");validateDisplay(id);activeDisplay=id;result=start(id,target);}
                    else if(command==3){int id=data.readInt();requireActive(id);MotionEvent event=MotionEvent.CREATOR.createFromParcel(data);try{setDisplay.invoke(event,id);if(Boolean.FALSE.equals(inject.invoke(inputManager,event,0)))throw new IllegalStateException("Input rejected");}finally{event.recycle();}}
                    else if(command==4){int id=data.readInt();requireActive(id);long now=SystemClock.uptimeMillis();for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){KeyEvent key=new KeyEvent(now,now,action,KeyEvent.KEYCODE_BACK,0);setDisplay.invoke(key,id);inject.invoke(inputManager,key,0);}}
                    else if(command==5){Bundle value=BridgeMedia.snapshot();reply.writeNoException();reply.writeBundle(value);return true;}
                    else if(command==6){BridgeMedia.transport(data.readString(),data.readInt(),data.readLong());}
                    else throw new SecurityException("Unsupported command");
                    reply.writeNoException();reply.writeString(result);
                }}catch(Exception error){Throwable cause=error;while(cause instanceof InvocationTargetException&&cause.getCause()!=null)cause=cause.getCause();reply.writeException(new IllegalStateException(cause.toString()));}finally{Binder.restoreCallingIdentity(identity);}
                return true;
            }
        };
        handler.post(attach);Looper.loop();
    }
    private static final Runnable attach=new Runnable(){public void run(){try{attachProvider();if(!readyPrinted){System.out.println("MG_NAVIGATION_BRIDGE_READY uid="+allowedUid);System.out.flush();readyPrinted=true;}}catch(Exception error){System.err.println("Waiting for launcher: "+error);handler.postDelayed(this,2000);}}};
    private static void attachProvider()throws Exception{
        Class<?> type=Class.forName("android.app.IActivityManager");Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        IBinder token=new Binder();String authority=CLIENT+".embedbridge";
        Object holder=type.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class).invoke(am,authority,0,token,"MGHome.Navigation");
        if(holder==null)throw new IllegalStateException("Launcher provider unavailable");
        try{
            Object provider=holder.getClass().getField("provider").get(holder);IBinder remote=((IInterface)provider).asBinder();
            Bundle extras=new Bundle();extras.putBinder("service",endpoint);extras.putInt("protocol",4);
            Bundle result=(Bundle)Class.forName("android.content.IContentProvider").getMethod("call",String.class,String.class,String.class,String.class,Bundle.class).invoke(provider,"com.android.shell",authority,"attach",null,extras);
            if(result==null||!result.getBoolean("attached"))throw new IllegalStateException("Companion not attached");
            if(providerBinder!=remote){providerBinder=remote;remote.linkToDeath(()->{providerBinder=null;activeDisplay=-1;handler.removeCallbacks(attach);handler.postDelayed(attach,1000);},0);}
        }finally{type.getMethod("removeContentProviderExternalAsUser",String.class,IBinder.class,int.class).invoke(am,authority,token,0);}
    }
    private static boolean isMap(String value){return "com.google.android.apps.maps".equals(value)||"com.waze".equals(value)||"com.google.android.youtube".equals(value)||"com.google.android.apps.youtube.music".equals(value);}
    private static void requireActive(int id){if(id<=0||id!=activeDisplay)throw new SecurityException("Display not active");}
    private static void validateDisplay(int id)throws Exception{
        if(id<=0)throw new SecurityException("Default display forbidden");
        Class<?> type=Class.forName("android.hardware.display.DisplayManagerGlobal");Object manager=type.getMethod("getInstance").invoke(null);Object info=type.getMethod("getDisplayInfo",int.class).invoke(manager,id);
        if(info==null)throw new IllegalStateException("Display disappeared");Class<?> data=info.getClass();
        if(data.getField("ownerUid").getInt(info)!=allowedUid||!((String)data.getField("name").get(info)).startsWith("MGHome.Navigation."))throw new SecurityException("Display not owned by MG Home");
    }
    private static String start(int id,String target)throws Exception{
        java.lang.Process process=new ProcessBuilder("/system/bin/am","start","-W","--display",Integer.toString(id),"--windowingMode","1","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",target).redirectErrorStream(true).start();
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();try(InputStream stream=process.getInputStream()){byte[] chunk=new byte[4096];int length;while((length=stream.read(chunk))!=-1)if(buffer.size()<16384)buffer.write(chunk,0,length);}
        int code=process.waitFor();String result=buffer.toString("UTF-8");if(code!=0||result.contains("Error:")||result.contains("Exception"))throw new IOException(result.trim());return result.trim();
    }
}
