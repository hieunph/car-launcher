package vn.tx8.check;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Standalone diagnostic UI. Captures only while the user is on the recording screen. */
public final class CheckActivity extends Activity {
    private static final int SAVE_REPORT = 51;
    private static final int BACKGROUND = Color.rgb(12,20,29);
    private static final int INK = Color.rgb(232,239,245);
    private static final int MUTED = Color.rgb(161,179,194);
    private static final String MIME = "application/zip";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private CaptureLog log = new CaptureLog();
    private CanProbe probe;
    private TextView status, details, exportStatus;
    private Button start, stop, mark, save, saveAs, share;
    private Spinner subjects;
    private String firmware;
    private Uri savedUri;
    private boolean saving, closed;
    private final Runnable tick = new Runnable() {
        @Override public void run() { render(); main.postDelayed(this,350); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) savedUri = state.getParcelable("saved_uri");
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24),dp(15),dp(24),dp(12));
        root.setBackgroundColor(BACKGROUND);
        TextView title = text("TX8 CAN Diagnostics",25,INK);
        title.setTypeface(Typeface.create("sans-serif-medium",0));
        root.addView(title);
        TextView intro = text("Ghi khi xe đỗ. Chọn nhóm, bắt đầu ghi, rồi đánh dấu trước mỗi thao tác trên xe.",13,MUTED);
        intro.setPadding(0,dp(5),0,dp(9));
        root.addView(intro);
        status = text("",15,INK);
        status.setPadding(dp(13),dp(8),dp(13),dp(8));
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.rgb(26,43,57));
        card.setCornerRadius(dp(12));
        status.setBackground(card);
        root.addView(status);

        String[] groups = {"Cửa / cốp / capo", "Điều hòa", "Đèn xe", "Phanh tay",
            "Số / camera lùi", "TPMS", "Động cơ / đồng hồ", "ACC / nguồn", "Thao tác khác"};
        subjects = new Spinner(this);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,groups);
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        subjects.setAdapter(choices);
        subjects.setContentDescription("Nhóm thao tác kiểm tra");
        start = button("Bắt đầu ghi",this::startCapture);
        mark = button("Đánh dấu thao tác",() -> {
            log.mark(String.valueOf(subjects.getSelectedItem()));
            Toast.makeText(this,"Đã đánh dấu",Toast.LENGTH_SHORT).show();
        });
        stop = button("Dừng ghi",() -> finishCapture("Đã dừng ghi CAN"));
        LinearLayout controls = row();
        add(controls,subjects,1.25f);
        for (Button item : new Button[]{start,mark,stop}) add(controls,item,1);
        root.addView(controls);

        ScrollView scroll = new ScrollView(this);
        details = text("Đang đọc thông số màn hình và firmware…",13,MUTED);
        details.setTypeface(Typeface.MONOSPACE);
        details.setTextIsSelectable(true);
        details.setPadding(dp(5),dp(9),dp(5),dp(9));
        scroll.addView(details);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout export = row();
        save = button("Lưu ZIP",() -> {
            if (Build.VERSION.SDK_INT >= 29) export(null);
            else chooseFile();
        });
        saveAs = button("Lưu sang…",this::chooseFile);
        share = button("Chia sẻ ZIP",this::share);
        for (Button item : new Button[]{save,saveAs,share}) add(export,item,1);
        root.addView(export);
        exportStatus = text("",12,MUTED);
        root.addView(exportStatus);
        setContentView(root);
        render();
        files.execute(() -> {
            FirmwareReport.Reading reading = FirmwareReport.read(this);
            main.post(() -> {
                if (closed) return;
                firmware = reading.report;
                int preview = Math.min(firmware.length(),14000);
                details.setText(firmware.substring(0,preview)
                    + (preview < firmware.length() ? "\n\nXem toàn bộ thông tin trong tệp ZIP." : ""));
                render();
            });
        });
    }

    @Override protected void onStart() { super.onStart(); tick.run(); }
    @Override protected void onStop() {
        main.removeCallbacks(tick);
        if (probe != null && probe.active()) finishCapture("Đã dừng ghi khi rời màn hình");
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putParcelable("saved_uri",savedUri);
    }
    @Override protected void onDestroy() {
        closed = true;
        main.removeCallbacks(tick);
        files.shutdown();
        super.onDestroy();
    }

    private void startCapture() {
        if (saving || probe != null && probe.active()) return;
        log = new CaptureLog();
        savedUri = null;
        exportStatus.setText("");
        probe = new CanProbe(getApplicationContext(),log);
        probe.start();
        render();
    }

    private void finishCapture(String reason) {
        if (probe != null) probe.stop(reason);
        render();
    }

    private void render() {
        String summary = log.summary();
        if (!summary.contentEquals(status.getText())) status.setText(summary);
        boolean recording = probe != null && probe.active();
        boolean canExport = firmware != null && !recording && !saving;
        start.setEnabled(!recording && !saving);
        stop.setEnabled(recording);
        mark.setEnabled(recording && log.capturingLive());
        save.setEnabled(canExport);
        saveAs.setEnabled(canExport);
        share.setEnabled(!recording && !saving && savedUri!=null);
    }

    private void chooseFile() {
        saving = true;
        render();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(MIME).putExtra(Intent.EXTRA_TITLE,filename());
        try { startActivityForResult(intent,SAVE_REPORT); }
        catch (RuntimeException denied) {
            saving = false;
            exportStatus.setText("Không tìm thấy trình lưu tệp. Trên Android 10 trở lên, dùng Lưu ZIP.");
            render();
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request != SAVE_REPORT) return;
        if (result == RESULT_OK && data != null && data.getData() != null) export(data.getData());
        else { saving=false; render(); }
    }

    private void export(Uri picked) {
        saving = true;
        render();
        CaptureLog report = log;
        String device = firmware, name = filename();
        files.execute(() -> {
            Uri output = picked;
            String result;
            try {
                if (output == null) output = createDownload(name);
                try (OutputStream stream = getContentResolver().openOutputStream(output,"wt")) {
                    if (stream == null) throw new IOException("No stream");
                    report.write(stream,device);
                }
                if (picked == null) {
                    ContentValues complete = new ContentValues();
                    complete.put(MediaStore.MediaColumns.IS_PENDING,0);
                    getContentResolver().update(output,complete,null,null);
                }
                result = picked == null ? "Đã lưu trong Tải xuống/TX8-Diagnostics/" + name : "Đã lưu ZIP vào vị trí đã chọn";
            } catch (Exception error) {
                if (picked == null && output != null) {
                    try { getContentResolver().delete(output,null,null); } catch (RuntimeException ignored) {}
                }
                output = null;
                result = "Không lưu được ZIP. Thử Lưu sang… và chọn thư mục khác.";
            }
            final Uri file = output;
            final String message = result;
            main.post(() -> {
                if (closed) return;
                if (file != null) savedUri = file;
                exportStatus.setText(message);
                saving = false;
                render();
            });
        });
    }

    private Uri createDownload(String name) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,MIME);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/TX8-Diagnostics");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if (uri == null) throw new IOException("Downloads unavailable");
        return uri;
    }

    private void share() {
        if (savedUri == null) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType(MIME).putExtra(Intent.EXTRA_STREAM,savedUri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("TX8 report",savedUri));
        try { startActivity(Intent.createChooser(send,"Chia sẻ báo cáo TX8")); }
        catch (RuntimeException error) { exportStatus.setText("Dùng trình quản lý tệp để sao chép ZIP đã lưu."); }
    }

    private static String filename() {
        return "TX8-CAN-" + new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date()) + ".zip";
    }
    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }
    private void add(LinearLayout parent,android.view.View child,float weight) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0,dp(48),weight);
        size.setMargins(dp(2),dp(3),dp(2),dp(3));
        parent.addView(child,size);
    }
    private Button button(String label,Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        return button;
    }
    private TextView text(String value,int size,int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        return view;
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
