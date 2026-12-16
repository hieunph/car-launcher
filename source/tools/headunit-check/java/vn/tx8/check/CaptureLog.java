package vn.tx8.check;

import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Bounded trace with separate initial snapshots and subsequently observed callbacks. */
final class CaptureLog {
    private static final int MAX_TRACE_CHARS = 4_000_000;
    private static final int MAX_VALUES = 128;
    private final long started = SystemClock.elapsedRealtime();
    private final long createdAt = System.currentTimeMillis();
    private final StringBuilder events = new StringBuilder();
    private final Map<Integer,Signal> signals = new TreeMap<>();
    private final JSONArray markers = new JSONArray();
    private String state = "Chưa ghi CAN";
    private volatile int profile;
    private int subscriptionCount, dropped, snapshots, live, serverBuild, canScanLimit;
    private boolean mainUnavailable;
    private long readyAt = -1, stoppedAt = -1;

    private static final class Signal {
        JSONObject snapshot, lastLive;
        int snapshotCount, liveCount, changes;
        long firstLive = -1, lastLiveAt = -1;
    }

    synchronized void status(String message) { if (stoppedAt < 0) state = message; }
    synchronized void subscribed() { if (stoppedAt < 0) subscriptionCount++; }
    synchronized void ready() { if (stoppedAt < 0) { readyAt = elapsed(); state = "Đang ghi bản tin CAN"; } }
    synchronized void plan(int build,int limit) { serverBuild=build; canScanLimit=limit; }
    synchronized void mainUnavailable() { mainUnavailable=true; }
    synchronized boolean capturingLive() { return readyAt >= 0 && stoppedAt < 0; }
    synchronized void finish(String reason) {
        if (stoppedAt >= 0) return;
        stoppedAt = elapsed();
        state = reason;
    }
    int profile() { return profile; }
    private long elapsed() { return SystemClock.elapsedRealtime() - started; }

    synchronized String summary() {
        return state + "\nProfile CAN " + (profile > 0 ? profile : "—")
            + "  ·  " + signals.size() + " mã nhận được  ·  " + live + " bản tin quan sát"
            + (dropped > 0 ? "  ·  Nhật ký chi tiết đã đạt giới hạn" : "");
    }

    synchronized void mark(String description) {
        if (capturingLive() && markers.length() < 200) markers.put(object("ms",elapsed(),"label",description));
    }

    synchronized void record(int module, int code, boolean snapshot, int[] integers, float[] decimals, String[] strings) {
        if (stoppedAt >= 0) return;
        if (module == 7 && code == 1000 && integers != null && integers.length == 1) profile = integers[0];
        JSONObject payload = new JSONObject();
        if (integers != null) {
            JSONArray array = new JSONArray();
            for (int i=0; i<Math.min(integers.length,MAX_VALUES); i++) array.put(integers[i]);
            put(payload,"ints",array);
            if (integers.length > MAX_VALUES) put(payload,"int_count",integers.length);
        }
        if (decimals != null) {
            JSONArray array = new JSONArray();
            for (int i=0; i<Math.min(decimals.length,MAX_VALUES); i++)
                array.put(Float.isFinite(decimals[i]) ? decimals[i] : JSONObject.NULL);
            put(payload,"floats",array);
            if (decimals.length > MAX_VALUES) put(payload,"float_count",decimals.length);
        }
        if (strings != null && strings.length > 0) {
            // Only the platform's version update strings are needed. Other text may include IDs.
            boolean version = (module == 0 && code == 34) || (module == 7 && code == 1005);
            if (version && strings.length == 1 && strings[0] != null && strings[0].length() <= 128
                && strings[0].matches("[A-Za-z0-9 ./_+()\\-]+")
                && !strings[0].matches("(?i).*(?<![A-Z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Z0-9]).*")) {
                put(payload,"version",strings[0]);
            } else put(payload,"omitted_string_count",strings.length);
        }
        long at = elapsed();
        int key = module*2000+code;
        Signal signal = signals.get(key);
        if (signal == null) {
            signal = new Signal();
            signals.put(key,signal);
        }
        String phase = snapshot ? "snapshot_channel" : readyAt >= 0 ? "observation" : "setup";
        if (snapshot) {
            signal.snapshotCount++;
            signal.snapshot = payload;
            snapshots++;
        } else if (readyAt >= 0) {
            if (signal.lastLive != null && !signal.lastLive.toString().equals(payload.toString())) signal.changes++;
            if (signal.firstLive < 0) signal.firstLive = at;
            signal.lastLive = payload;
            signal.lastLiveAt = at;
            signal.liveCount++;
            live++;
        }
        if (events.length() < MAX_TRACE_CHARS) {
            events.append(object("ms",at,"module",module,"code",code,"phase",phase,"payload",payload)).append('\n');
        } else dropped++;
    }

    void write(OutputStream output, String firmware) throws IOException {
        String metadata, rows;
        synchronized (this) {
            metadata = summaryJson().toString();
            rows = events.toString();
        }
        try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            entry(zip,"firmware.txt",firmware);
            entry(zip,"can-summary.json",metadata);
            entry(zip,"can-events.jsonl",rows);
            entry(zip,"README.txt","Module 7 là CAN TX8. Module 0 là trạng thái nền tảng Main/MCU.\n"
                + "Mã update thuộc Binder FYT. Dữ liệu không chứa CAN arbitration ID hoặc khung CAN vật lý.\n"
                + "snapshot_channel có thể lấy từ bộ đệm, kể cả giá trị mặc định.\n"
                + "observation là callback nhận sau khi thiết lập xong. Đối chiếu mốc markers trong can-summary.json và thao tác thực tế.\n"
                + "Không có callback trong một lần thử chưa đủ để kết luận xe không hỗ trợ.\n"
                + "Chuỗi ngoài MCU/CAN firmware bị bỏ. Mã chưa rõ ý nghĩa giữ ở dạng gốc để phân tích.\n");
        }
    }

    private JSONObject summaryJson() {
        JSONArray list = new JSONArray();
        for (Map.Entry<Integer,Signal> entry : signals.entrySet()) {
            int module = entry.getKey()/2000, code = entry.getKey()%2000;
            Signal s = entry.getValue();
            list.put(object("module",module,"code",code,"label",label(module,code),
                "snapshot_count",s.snapshotCount,"snapshot",s.snapshot,"observations",s.liveCount,
                "changes_between_observations",s.changes,"first_observed_ms",s.firstLive,
                "last_observed_ms",s.lastLiveAt,"last_observation",s.lastLive));
        }
        return object("schema",1,"created_unix_ms",createdAt,"status",state,
            "profile",profile,"subscriptions_sent",subscriptionCount,"ready_ms",readyAt,
            "stopped_ms",stoppedAt,"snapshot_count",snapshots,"observation_count",live,
            "mainserver_version_code",serverBuild,"can_scan_end_exclusive",canScanLimit,
            "main_module_unavailable",mainUnavailable,"omitted_events",dropped,"markers",markers,"signals",list);
    }

    private static void entry(ZipOutputStream zip,String name,String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String label(int module, int code) {
        if (module == 0) {
            switch (code) {
                case 4: return "Lamp signal (Main)";
                case 7: return "Handbrake signal (Main)";
                case 12: return "Reverse-camera signal (Main)";
                case 34: return "MCU version";
                case 40: return "Outside temperature (Main encoding)";
                case 41: return "Steering/reverse trajectory (Main encoding)";
                case 50: return "ACC";
                default: return "";
            }
        }
        if (code == 1000) return "CAN profile";
        if (code == 1005) return "CAN box version";
        if ((profile & 65535) != 273) return "";
        if (code >= 1 && code <= 4) return "Door " + new String[]{"FL","FR","RL","RR"}[code-1];
        if (code >= 160 && code <= 172) return "TPMS";
        switch (code) {
            case 5: return "Tailgate";
            case 10: return "Climate power";
            case 11: return "A/C";
            case 21: return "Fan level";
            case 27: return "Left temperature setpoint";
            case 28: return "Right temperature setpoint";
            default: return "";
        }
    }

    private static JSONObject object(Object... pairs) {
        JSONObject result = new JSONObject();
        for (int i=0; i<pairs.length; i+=2) put(result,(String)pairs[i],pairs[i+1]);
        return result;
    }

    private static void put(JSONObject target,String key,Object value) {
        try { target.put(key,value == null ? JSONObject.NULL : value); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }
}
