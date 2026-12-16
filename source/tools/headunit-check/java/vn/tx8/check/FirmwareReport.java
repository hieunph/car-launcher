package vn.tx8.check;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.ComponentInfo;
import android.os.Environment;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.view.Display;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

final class FirmwareReport {
    // Public certificates from AOSP platform/build/target/product/security, not private keys.
    static final String AOSP_PLATFORM = "C8A2E9BCCF597C2FB6DC66BEE293FC13F2FC47EC77BC6B2B0D52C11F51192AB8";
    static final String AOSP_TESTKEY = "A40DA80A59D170CAA950CF15C18C454D47A39B26989D8B640ECD745BA71BF5DC";
    static final class Reading {
        final String summary, report;
        Reading(String summary, String report) { this.summary = summary; this.report = report; }
    }
    static Reading read(Activity activity) {
        StringBuilder out = new StringBuilder("TX8 CAN DIAGNOSTICS 2.0\n");
        out.append("Ngày kiểm tra: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(new java.util.Date())).append('\n');
        out.append("Đọc thông số Android và thông tin firmware mà ứng dụng cài thường truy cập được.\n");
        out.append("Không thu thập tài khoản, vị trí, serial, Android ID hoặc danh sách ứng dụng cá nhân.\n\n");
        String summary;
        try {
            PackageManager pm = activity.getPackageManager();
            Map<String, String> properties = new LinkedHashMap<>();
            for (String key : new String[]{"ro.fyt.platform", "sys.fyt.platform", "ro.fyt.mcu_type",
                "sys.fyt.mcu_cus_id", "ro.build.fytmanufacturer", "ro.product.fytmanufacturer", "ro.build.fyt", "ro.build.version.sdk", "ro.build.version.release", "ro.build.type", "ro.build.tags", "ro.boot.hardware", "ro.soc.model", "ro.soc.manufacturer", "ro.sf.lcd_density",
                "ro.product.cpu.abi", "ro.build.version.incremental", "sys.lsec.pip_rect", "sys.lsec.force_pip"}) properties.put(key, property(key));
            out.append("THIẾT BỊ\nHãng: ").append(Build.MANUFACTURER).append("\nModel: ").append(Build.MODEL).append("\nBoard: ").append(Build.BOARD).append("\nHardware: ").append(Build.HARDWARE).append("\nProduct: ").append(Build.PRODUCT).append("\nDisplay: ").append(Build.DISPLAY).append("\nFingerprint: ").append(Build.FINGERPRINT).append("\nAndroid công bố: ").append(Build.VERSION.RELEASE).append("\nAPI thực tế: ").append(Build.VERSION.SDK_INT).append("\nSecurity patch: ").append(Build.VERSION.SECURITY_PATCH).append("\nABI: ").append(java.util.Arrays.toString(Build.SUPPORTED_ABIS)).append("\n\nTHUỘC TÍNH FIRMWARE\n");
            for (Map.Entry<String, String> pair : properties.entrySet()) out.append(pair.getKey()).append(" = ").append(pair.getValue()).append('\n');
            displayAndHardware(activity,out);
            List<String> platform = signatures(pm, "android");
            boolean publicPlatform = platform.size() == 1 && platform.get(0).equals(AOSP_PLATFORM);
            boolean publicTest = platform.size() == 1 && platform.get(0).equals(AOSP_TESTKEY);
            boolean syuSystem = isSystem(pm, "com.syu.ms");
            String fytCode = value(properties, "ro.fyt.platform");
            boolean fytProperty = !fytCode.isEmpty() || !value(properties, "ro.build.fytmanufacturer").isEmpty() || !value(properties, "ro.product.fytmanufacturer").isEmpty();
            boolean fytEvidence = fytProperty || syuSystem;
            out.append("\nCHỮ KÝ NỀN TẢNG\nandroid SHA-256: ").append(platform).append('\n');
            out.append("Đối chiếu AOSP platform: ").append(publicPlatform ? "TRÙNG" : "KHÔNG TRÙNG / KHÔNG ĐỌC ĐƯỢC").append('\n');
            out.append("Đối chiếu AOSP testkey: ").append(publicTest ? "TRÙNG" : "KHÔNG TRÙNG / KHÔNG ĐỌC ĐƯỢC").append('\n');
            out.append("Trùng chứng thư chỉ là điều kiện ký; chưa chứng minh quyền cài hệ thống, nhúng Maps hoặc tự khởi động.\n");
            out.append("\nỨNG DỤNG FIRMWARE / HOME\n");
            Set<String> packages = new LinkedHashSet<>();
            for (String pkg : new String[]{"android", "com.syu.ms", "com.syu.canbus", "com.syu.car", "com.syu.settings", "com.android.launcher", "com.android.launcher2", "com.android.launcher3", "com.android.launcher66", "vn.tx8.waze.preview"}) packages.add(pkg);
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo selected = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            out.append("HOME hiện tại: ").append(selected == null || selected.activityInfo == null ? "Không xác định" : selected.activityInfo.packageName + "/" + selected.activityInfo.name).append('\n');
            for (ResolveInfo info : pm.queryIntentActivities(home, 0)) if (info.activityInfo != null) packages.add(info.activityInfo.packageName);
            for (ApplicationInfo app : pm.getInstalledApplications(0)) {
                String name=app.packageName;
                if ((app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0
                    &&(name.startsWith("com.syu.")||name.contains(".fyt.")||name.contains("canbus")||name.contains("canbox")||name.contains("carui")))
                    packages.add(name);
            }
            for (String pkg : packages) {
                try {
                    PackageInfo info = pm.getPackageInfo(pkg,PackageManager.GET_ACTIVITIES|PackageManager.GET_SERVICES|
                        PackageManager.GET_RECEIVERS|PackageManager.GET_PROVIDERS); ApplicationInfo app = info.applicationInfo;
                    out.append(pkg).append(" · ").append(info.versionName).append(" · code=").append(info.versionCode)
                        .append(" · target=").append(app.targetSdkVersion).append(" · uid=").append(app.uid).append(" · system=").append(isSystem(pm, pkg)).append(" · enabled=").append(app.enabled).append('\n');
                    out.append("  SHA-256: ").append(signatures(pm, pkg)).append('\n');
                    out.append("  Cùng chữ ký android: ").append(pm.checkSignatures("android", pkg) == PackageManager.SIGNATURE_MATCH).append('\n');
                    if (isSystem(pm,pkg)&&!"android".equals(pkg)) {
                        out.append("  APK: ").append(app.sourceDir).append(" · splits: ")
                            .append(info.splitNames==null?"—":java.util.Arrays.toString(info.splitNames)).append('\n');
                        components(out,"service",info.services);
                        components(out,"activity",info.activities);
                        components(out,"receiver",info.receivers);
                        components(out,"provider",info.providers);
                    }
                } catch (PackageManager.NameNotFoundException absent) { out.append(pkg).append(": không tìm thấy / không hiển thị\n"); }
            }
            summary=fytEvidence?"Có dấu hiệu FYT/SYU":"Chưa nhận diện nền tảng FYT";
            out.append("\nNỀN TẢNG\n").append(summary).append('\n');
            for (String name : new String[]{"android.app.ActivityView","android.os.sprdpower.AppPowerSaveConfig"}) {
                out.append(name).append(": ");
                try { Class.forName(name,false,activity.getClassLoader()); out.append("nhìn thấy lớp"); }
                catch (ClassNotFoundException|LinkageError denied) { out.append("không nhìn thấy từ APK thường"); }
                out.append('\n');
            }
        } catch (Exception error) {
            summary = "Chưa hoàn tất kiểm tra. Có thể chia sẻ báo cáo để đối chiếu.";
            out.append("\nLỗi: ").append(error.getClass().getSimpleName()).append(": ").append(error.getMessage()).append('\n');
        }
        return new Reading(summary, out.toString());
    }
    private static void displayAndHardware(Activity activity,StringBuilder out) {
        Display display=activity.getWindowManager().getDefaultDisplay();
        DisplayMetrics panel=new DisplayMetrics(), usable=new DisplayMetrics();
        display.getRealMetrics(panel);
        display.getMetrics(usable);
        out.append("\nMÀN HÌNH / PHẦN CỨNG\n")
            .append("Hiển thị thực: ").append(panel.widthPixels).append('x').append(panel.heightPixels)
            .append(" px; vùng app: ").append(usable.widthPixels).append('x').append(usable.heightPixels)
            .append(" px; mật độ ").append(panel.densityDpi).append(" dpi; xoay ").append(display.getRotation()*90).append("°\n");
        for (Display.Mode mode : display.getSupportedModes())
            out.append("  Mode ").append(mode.getModeId()).append(": ").append(mode.getPhysicalWidth()).append('x')
                .append(mode.getPhysicalHeight()).append(" @ ").append(mode.getRefreshRate()).append(" Hz\n");
        ActivityManager manager=activity.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        StatFs space=new StatFs(Environment.getDataDirectory().getPath());
        out.append("CPU logic: ").append(Runtime.getRuntime().availableProcessors())
            .append(" · OpenGL ES: ").append(manager.getDeviceConfigurationInfo().getGlEsVersion())
            .append("\nRAM tổng/khả dụng: ").append(memory.totalMem).append('/').append(memory.availMem)
            .append(" bytes\nPhân vùng dữ liệu tổng/khả dụng: ").append(space.getTotalBytes()).append('/')
            .append(space.getAvailableBytes()).append(" bytes\n");
        for (android.content.pm.FeatureInfo feature: activity.getPackageManager().getSystemAvailableFeatures()) {
            String name=feature.name;
            if (name!=null&&(name.contains("bluetooth")||name.contains("usb")||name.contains("location")
                ||name.contains("automotive")||name.contains("wifi")||name.contains("ethernet")))
                out.append("  Feature ").append(name).append('\n');
        }
    }
    private static void components(StringBuilder out,String kind,ComponentInfo[] values) {
        if (values==null) return;
        for (ComponentInfo value : values) {
            String permission=null;
            if (value instanceof android.content.pm.ActivityInfo) permission=((android.content.pm.ActivityInfo)value).permission;
            else if (value instanceof android.content.pm.ServiceInfo) permission=((android.content.pm.ServiceInfo)value).permission;
            else if (value instanceof android.content.pm.ProviderInfo) {
                android.content.pm.ProviderInfo provider=(android.content.pm.ProviderInfo)value;
                permission="read="+provider.readPermission+",write="+provider.writePermission;
            }
            out.append("  ").append(kind).append(' ').append(value.name).append(" · exported=")
                .append(value.exported).append(" · enabled=").append(value.enabled);
            if (permission!=null) out.append(" · permission=").append(permission);
            out.append('\n');
        }
    }
    private static String value(Map<String, String> map, String key) { String text = map.get(key); return text == null || text.startsWith("[") ? "" : text.trim(); }
    private static boolean isSystem(PackageManager pm, String pkg) {
        try { return (pm.getApplicationInfo(pkg, 0).flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0; }
        catch (PackageManager.NameNotFoundException absent) { return false; }
    }
    @SuppressWarnings("deprecation") private static List<String> signatures(PackageManager pm, String pkg) {
        List<String> hashes = new ArrayList<>();
        try {
            PackageInfo info = pm.getPackageInfo(pkg, Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES);
            Signature[] current = Build.VERSION.SDK_INT >= 28 ? info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners() : info.signatures;
            if (current != null) for (Signature signature : current) {
                StringBuilder hash = new StringBuilder();
                for (byte value : MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())) hash.append(String.format(Locale.ROOT, "%02X", value & 255));
                hashes.add(hash.toString());
            }
        } catch (Exception ignored) { /* Report an empty result, never assume a key matches. */ }
        return hashes;
    }
    private static String property(String key) {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/getprop", key).redirectErrorStream(true).start();
            if (!process.waitFor(1000, TimeUnit.MILLISECONDS)) return "[hết thời gian đọc]";
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                if (process.exitValue() != 0) return "[không đọc được]";
                return line == null ? "" : line.trim();
            }
        } catch (Exception error) { return "[không đọc được]"; }
        finally { if (process != null) process.destroy(); }
    }
}
