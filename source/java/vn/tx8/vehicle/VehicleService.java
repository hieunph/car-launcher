package vn.tx8.vehicle;

import android.app.*;
import android.bluetooth.BluetoothAdapter;
import android.content.*;
import android.os.*;
import java.util.function.Consumer;
import vn.tx8.vehicle.core.ClimateAction;

/** Connection owner: survives leaving Home, closes links on screen off, reconnects on wake. */
public final class VehicleService extends Service {
    private static volatile FytCanSource activeCan;
    private FytCanSource can;private BluetoothObdSource obd;private SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());private boolean screenOn;
    private final BroadcastReceiver screen=new BroadcastReceiver(){public void onReceive(Context c,Intent i){if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){screenOn=false;stopSources();VehicleData.canStatus="CAN tạm dừng khi màn hình tắt";VehicleData.obdStatus="OBD tạm dừng khi màn hình tắt";}else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())){screenOn=true;startSources();}else if(screenOn){if(obd!=null){obd.stop();obd=null;}startSources();}}};
    private final Runnable notice=new Runnable(){public void run(){if(VehicleData.running){getSystemService(NotificationManager.class).notify(73,notification());main.postDelayed(this,15000);}}};
    public static boolean climateWritable(){
        FytCanSource source=activeCan;
        return source!=null&&source.climateWritable();
    }
    public static boolean requestClimate(ClimateAction action,Consumer<Boolean> result){
        FytCanSource source=activeCan;
        return source!=null&&source.requestClimate(action,result);
    }
    public static void ensure(Context context){try{context.startForegroundService(new Intent(context,VehicleService.class));}catch(RuntimeException e){VehicleData.canStatus="Chờ mở launcher để kết nối nguồn xe";}}
    public static void reconnect(Context context){try{context.startForegroundService(new Intent(context,VehicleService.class).setAction("vn.tx8.vehicle.RECONNECT"));}catch(RuntimeException ignored){}}
    @Override public void onCreate(){super.onCreate();prefs=getSharedPreferences("tx8_home",0);NotificationManager manager=getSystemService(NotificationManager.class);NotificationChannel channel=new NotificationChannel("vehicle_read","Thông tin xe",NotificationManager.IMPORTANCE_LOW);channel.setSound(null,null);channel.enableVibration(false);manager.createNotificationChannel(channel);startForeground(73,notification());VehicleData.running=true;PowerManager power=getSystemService(PowerManager.class);screenOn=power.isInteractive();IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);f.addAction(android.bluetooth.BluetoothDevice.ACTION_BOND_STATE_CHANGED);registerReceiver(screen,f);main.post(notice);}
    @Override public int onStartCommand(Intent intent,int flags,int id){startForeground(73,notification());if(intent!=null&&"vn.tx8.vehicle.RECONNECT".equals(intent.getAction()))stopSources();if(screenOn)startSources();return START_STICKY;}
    private Notification notification(){Intent launch=new Intent(this,vn.tx8.home.HomeActivity.class);PendingIntent content=PendingIntent.getActivity(this,73,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);return new Notification.Builder(this,"vehicle_read").setSmallIcon(getResources().getIdentifier("mg_logo","drawable",getPackageName())).setContentTitle("MG Home · Thông tin xe").setContentText("CAN và OBD · tự kết nối khi nguồn khả dụng").setOngoing(true).setContentIntent(content).build();}
    private void startSources(){String mode=prefs.getString("vehicle_source","auto");if("off".equals(mode)){stopSources();VehicleData.canStatus="Đã tắt kết nối nguồn xe";VehicleData.obdStatus="Đã tắt kết nối nguồn xe";stopSelf();return;}if(!"obd".equals(mode)&&can==null){can=new FytCanSource(this);activeCan=can;can.start();}else if("obd".equals(mode))VehicleData.canStatus="Không dùng CAN trong chế độ OBD";if(!"can".equals(mode)&&obd==null){obd=new BluetoothObdSource(this);obd.start();}else if("can".equals(mode))VehicleData.obdStatus="Không dùng OBD trong chế độ CAN";}
    private void stopSources(){if(can!=null){activeCan=null;can.stop();can=null;}if(obd!=null){obd.stop();obd=null;}}
    @Override public void onDestroy(){VehicleData.running=false;main.removeCallbacks(notice);stopSources();unregisterReceiver(screen);stopForeground(true);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
