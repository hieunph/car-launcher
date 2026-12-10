package vn.tx8.wyn;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import java.security.MessageDigest;

/** Explicit app entry points. No automatic clicks or changes to WYN's permissions/settings. */
public final class WynIntegration {
    public static final String PACKAGE="com.wynauto.wyn";
    // Google Play signing certificate verified against the installed official 2.4.0 split APKs.
    private static final String CERT_SHA256="dbcdb39f46d48e6a85707271f814640e117143027e88b59caf4fa8cbbe729014";
    private WynIntegration(){}
    public static boolean installed(Context context){return context.getPackageManager().getLaunchIntentForPackage(PACKAGE)!=null;}
    public static String version(Context context){try{return context.getPackageManager().getPackageInfo(PACKAGE,0).versionName;}catch(PackageManager.NameNotFoundException error){return "Chưa cài";}}
    public static boolean knownBubbleLayout(Context context){try{PackageInfo info=context.getPackageManager().getPackageInfo(PACKAGE,0);return info.versionCode==110&&"2.4.0".equals(info.versionName);}catch(PackageManager.NameNotFoundException error){return false;}}
    public static boolean trusted(Context context){
        try{
            byte[] expected=new byte[32];for(int i=0;i<32;i++)expected[i]=(byte)Integer.parseInt(CERT_SHA256.substring(i*2,i*2+2),16);
            if(Build.VERSION.SDK_INT>=28)return context.getPackageManager().hasSigningCertificate(PACKAGE,expected,PackageManager.CERT_INPUT_SHA256);
            @SuppressWarnings("deprecation") PackageInfo info=context.getPackageManager().getPackageInfo(PACKAGE,PackageManager.GET_SIGNATURES);
            @SuppressWarnings("deprecation") android.content.pm.Signature[] signatures=info.signatures;
            return signatures!=null&&signatures.length==1&&MessageDigest.isEqual(expected,MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()));
        }catch(Exception error){return false;}
    }
    public static void open(Activity activity){
        Intent intent=activity.getPackageManager().getLaunchIntentForPackage(PACKAGE);
        if(intent==null){store(activity);return;}
        try{activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(RuntimeException error){Toast.makeText(activity,"Chưa mở được WYN trên thiết bị này",Toast.LENGTH_LONG).show();}
    }
    public static void store(Activity activity){
        try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+PACKAGE)));}
        catch(RuntimeException error){try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+PACKAGE)));}catch(RuntimeException missing){Toast.makeText(activity,"Chưa mở được Google Play",Toast.LENGTH_LONG).show();}}
    }
    public static void permissions(Activity activity){activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+PACKAGE)));}
}
