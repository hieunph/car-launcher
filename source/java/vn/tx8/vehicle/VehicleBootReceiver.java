package vn.tx8.vehicle;
import android.content.*;
public final class VehicleBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())&&!"off".equals(context.getSharedPreferences("tx8_home",0).getString("vehicle_source","auto")))VehicleService.ensure(context);}
}
