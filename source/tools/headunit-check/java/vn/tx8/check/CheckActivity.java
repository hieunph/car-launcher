package vn.tx8.check;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Read-only head-unit identification. No root, ADB, network or system-setting access. */
public final class CheckActivity extends Activity {
    private static final int SAVE_REPORT = 51;
    private static final int INK = Color.rgb(232, 239, 245);
    private static final int MUTED = Color.rgb(161, 179, 194);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView result, details;
    private Button refresh, save, share, copy;
    private String report = "";
    private volatile boolean closed;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(12, 20, 29));
        getWindow().setNavigationBarColor(Color.rgb(12, 20, 29));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(18), dp(28), dp(16));
        root.setBackgroundColor(Color.rgb(12, 20, 29));
        root.addView(text("Texpad Check", 26, INK));
        TextView intro = text("Kiểm tra cơ chế chạy độc lập cho MG Home · Không cần kết nối máy tính", 15, MUTED);
        intro.setPadding(0, dp(6), 0, dp(12)); root.addView(intro);
        result = text("", 17, INK);
        result.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable card = new GradientDrawable(); card.setColor(Color.rgb(26, 43, 57)); card.setCornerRadius(dp(14)); result.setBackground(card);
        root.addView(result, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        details = text("", 13, MUTED); details.setTypeface(Typeface.MONOSPACE); details.setTextIsSelectable(true);
        details.setPadding(0, dp(14), 0, dp(14)); scroll.addView(details);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout actions = new LinearLayout(this);
        refresh = button("Kiểm tra lại", () -> scan());
        save = button("Lưu báo cáo", () -> saveReport());
        share = button("Chia sẻ", () -> shareReport());
        copy = button("Sao chép", () -> {
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("TX8 firmware", report));
            Toast.makeText(this, "Đã sao chép báo cáo", Toast.LENGTH_SHORT).show();
        });
        for (Button item : new Button[]{refresh, save, share, copy}) {
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(52), 1); size.setMargins(dp(3), 0, dp(3), 0); actions.addView(item, size);
        }
        root.addView(actions); setContentView(root); scan();
    }

    private void scan() {
        enable(false); result.setText("Đang đọc thông tin firmware…");
        worker.execute(() -> {
            final FirmwareReport.Reading reading = FirmwareReport.read(this);
            runOnUiThread(() -> { if (closed) return; report = reading.report; result.setText(reading.summary); details.setText(report); enable(true); });
        });
    }
    private void enable(boolean ready) { for (Button item : new Button[]{refresh, save, share, copy}) item.setEnabled(ready); }
    private Button button(String label, Runnable action) { Button item = new Button(this); item.setText(label); item.setTextSize(14); item.setAllCaps(false); item.setOnClickListener(v -> action.run()); return item; }
    private TextView text(String value, int size, int color) { TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color); view.setLineSpacing(dp(4), 1); return view; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void saveReport() {
        try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, "TX8-firmware-check.txt"), SAVE_REPORT); }
        catch (RuntimeException error) { Toast.makeText(this, "Firmware không có trình lưu tệp. Dùng Chia sẻ hoặc Sao chép.", Toast.LENGTH_LONG).show(); }
    }
    private void shareReport() {
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "TX8 firmware check").putExtra(Intent.EXTRA_TEXT, report), "Gửi báo cáo firmware")); }
        catch (RuntimeException error) { Toast.makeText(this, "Chưa có ứng dụng chia sẻ. Dùng Lưu báo cáo hoặc Sao chép.", Toast.LENGTH_LONG).show(); }
    }
    @Override protected void onActivityResult(int request, int status, Intent data) {
        super.onActivityResult(request, status, data);
        if (request != SAVE_REPORT || status != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri destination = data.getData(); final String snapshot = report;
        worker.execute(() -> {
            String message;
            try (OutputStream stream = getContentResolver().openOutputStream(destination, "wt")) {
                if (stream == null) throw new java.io.IOException("No output stream");
                stream.write(snapshot.getBytes(StandardCharsets.UTF_8)); message = "Đã lưu báo cáo firmware";
            } catch (Exception error) { message = "Không lưu được báo cáo. Thử Chia sẻ hoặc Sao chép."; }
            final String outcome = message; runOnUiThread(() -> { if (!closed) Toast.makeText(this, outcome, Toast.LENGTH_LONG).show(); });
        });
    }
    @Override protected void onDestroy() { closed = true; worker.shutdownNow(); super.onDestroy(); }
}

final class FirmwareReport {
    // Public certificates from AOSP platform/build/target/product/security, not private keys.
    static final String AOSP_PLATFORM = "C8A2E9BCCF597C2FB6DC66BEE293FC13F2FC47EC77BC6B2B0D52C11F51192AB8";
    static final String AOSP_TESTKEY = "A40DA80A59D170CAA950CF15C18C454D47A39B26989D8B640ECD745BA71BF5DC";
    static final class Reading {
        final String summary, report;
        Reading(String summary, String report) { this.summary = summary; this.report = report; }
    }
    static Reading read(Activity activity) {
        StringBuilder out = new StringBuilder("TEXPAD CHECK 1.0\n");
        out.append("Ngày kiểm tra: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(new java.util.Date())).append('\n');
        out.append("Chỉ đọc firmware; không chạy su/ADB, không đổi cài đặt hay gửi lệnh CAN.\n");
        out.append("Không thu thập tài khoản, vị trí, serial, Android ID hoặc danh sách ứng dụng cá nhân.\n\n");
        String summary;
        try {
            PackageManager pm = activity.getPackageManager();
            Map<String, String> properties = new LinkedHashMap<>();
            for (String key : new String[]{"ro.fyt.platform", "ro.build.fytmanufacturer", "ro.product.fytmanufacturer", "ro.build.fyt", "ro.build.version.sdk", "ro.build.version.release", "ro.build.type", "ro.build.tags", "ro.boot.hardware", "ro.soc.model", "sys.lsec.pip_rect", "sys.lsec.force_pip"}) properties.put(key, property(key));
            out.append("THIẾT BỊ\nHãng: ").append(Build.MANUFACTURER).append("\nModel: ").append(Build.MODEL).append("\nBoard: ").append(Build.BOARD).append("\nHardware: ").append(Build.HARDWARE).append("\nProduct: ").append(Build.PRODUCT).append("\nDisplay: ").append(Build.DISPLAY).append("\nFingerprint: ").append(Build.FINGERPRINT).append("\nAndroid công bố: ").append(Build.VERSION.RELEASE).append("\nAPI thực tế: ").append(Build.VERSION.SDK_INT).append("\nSecurity patch: ").append(Build.VERSION.SECURITY_PATCH).append("\nABI: ").append(java.util.Arrays.toString(Build.SUPPORTED_ABIS)).append("\n\nTHUỘC TÍNH FIRMWARE\n");
            for (Map.Entry<String, String> pair : properties.entrySet()) out.append(pair.getKey()).append(" = ").append(pair.getValue()).append('\n');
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
            for (String pkg : packages) {
                try {
                    PackageInfo info = pm.getPackageInfo(pkg, 0); ApplicationInfo app = info.applicationInfo;
                    out.append(pkg).append(" · ").append(info.versionName).append(" · uid=").append(app.uid).append(" · system=").append(isSystem(pm, pkg)).append(" · enabled=").append(app.enabled).append('\n');
                    out.append("  SHA-256: ").append(signatures(pm, pkg)).append('\n');
                    out.append("  Cùng chữ ký android: ").append(pm.checkSignatures("android", pkg) == PackageManager.SIGNATURE_MATCH).append('\n');
                } catch (PackageManager.NameNotFoundException absent) { out.append(pkg).append(": không tìm thấy / không hiển thị\n"); }
            }
            out.append("\nDẤU HIỆU HỖ TRỢ\n");
            out.append("Dấu hiệu FYT: ").append(fytEvidence).append(" (thuộc tính=").append(fytProperty).append(", com.syu.ms hệ thống=").append(syuSystem).append(")\n");
            for (String name : new String[]{"android.app.ActivityView", "android.os.sprdpower.AppPowerSaveConfig"}) {
                String status;
                try { Class.forName(name, false, activity.getClassLoader()); status = "Có thể nạp lớp; chưa kiểm tra quyền sử dụng"; }
                catch (Throwable denied) { status = "Không nhìn thấy từ APK thường; không kết luận firmware thiếu tính năng"; }
                out.append(name).append(": ").append(status).append('\n');
            }
            for (String path : new String[]{"/oem/app/pwctl_config.xml", "/system/bin/su", "/system/xbin/su", "/sbin/su"}) {
                File file = new File(path); out.append(path).append(": ").append(file.exists() ? "nhìn thấy" : "không nhìn thấy / bị giới hạn").append('\n');
            }
            out.append("Thấy file su không đồng nghĩa có quyền root; không thấy không loại trừ root.\n");
            if (fytEvidence && publicPlatform) summary = "Có dấu hiệu FYT và trùng chứng thư AOSP platform.\nƯu tiên thử bản ký nền tảng + ActivityView; chưa xác nhận tương thích trên xe.";
            else if (fytEvidence && publicTest) summary = "Có dấu hiệu FYT và trùng chứng thư AOSP testkey.\nCần đối chiếu bản ký phù hợp; chưa xác nhận ActivityView trên xe.";
            else if (fytEvidence) summary = "Có dấu hiệu FYT/SYU.\nƯu tiên kiểm tra PiP native và tự chạy ACC; chữ ký nền tảng cần đối chiếu riêng.";
            else summary = "Chưa đủ dấu hiệu xác nhận FYT.\nCần đối chiếu firmware; không chọn cơ chế chỉ dựa trên thương hiệu hoặc tên chip.";
            out.append("\nĐÁNH GIÁ SƠ BỘ\n").append(summary).append('\n');
            out.append("\nCHƯA KIỂM CHỨNG\n- Broadcast ACCON/ACCOFF thực tế và cơ chế giữ ứng dụng khi ngủ.\n- Quyền thực thi ActivityView hoặc PiP FYT, bố cục đầy đủ của Google Maps.\n- Khả năng cập nhật USB/lsec của đúng firmware.\n- Root và quyền hệ thống thực tế.\n");
        } catch (Exception error) {
            summary = "Chưa hoàn tất kiểm tra. Có thể chia sẻ báo cáo để đối chiếu.";
            out.append("\nLỗi: ").append(error.getClass().getSimpleName()).append(": ").append(error.getMessage()).append('\n');
        }
        out.append("\nNGUỒN ĐỐI CHIẾU\nhttps://github.com/vasyl91/FYT-Launcher-Mod\nhttps://github.com/Vasilich/FYT_CustomService\nhttps://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security/\n");
        return new Reading(summary, out.toString());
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
