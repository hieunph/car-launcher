package vn.tx8.map;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.ForwardingSource;
import okio.Okio;
import org.maplibre.android.module.http.HttpRequestUtil;

final class MapNetwork {
    static final String AGENT = "MGHome/0.17.0 (https://github.com/hieunph/car-launcher)";
    static final long OFFLINE_BYTES = 46_000_000L;
    private static volatile AtomicLong remaining;
    private static boolean initialized;

    static synchronized void install(Context context) {
        if (initialized) return;
        Context app = context.getApplicationContext();
        Dispatcher dispatcher = new Dispatcher();
        dispatcher.setMaxRequests(4);
        dispatcher.setMaxRequestsPerHost(4);
        OkHttpClient client = new OkHttpClient.Builder().dispatcher(dispatcher).addNetworkInterceptor(chain -> {
            okhttp3.Request request = chain.request();
            okhttp3.Request.Builder headers = request.newBuilder().removeHeader("TomTom-Api-Key");
            String host = request.url().host();
            if ("tiles.openfreemap.org".equals(host)) headers.header("User-Agent", AGENT);
            if (request.url().isHttps() && "api.tomtom.com".equals(host)
                    && request.url().encodedPath().startsWith("/maps/orbis/traffic/")) {
                String key = TrafficLayer.key(app);
                if (!key.isEmpty()) headers.header("TomTom-Api-Key", key);
            }
            Response response = chain.proceed(headers.build());
            AtomicLong budget = remaining;
            if (budget == null || !"tiles.openfreemap.org".equals(host) || response.body() == null) return response;
            return response.newBuilder().body(limit(response.body(), budget)).build();
        }).build();
        HttpRequestUtil.setOkHttpClient(client);
        HttpRequestUtil.setPrintRequestUrlOnFailure(false);
        initialized = true;
    }

    private static ResponseBody limit(ResponseBody body, AtomicLong budget) {
        BufferedSource source = Okio.buffer(new ForwardingSource(body.source()) {
            @Override public long read(Buffer sink, long byteCount) throws IOException {
                long count = super.read(sink, byteCount);
                if (count > 0 && budget.addAndGet(-count) < 0) throw new IOException("Giới hạn tải bản đồ");
                return count;
            }
        });
        return new ResponseBody() {
            @Override public okhttp3.MediaType contentType() { return body.contentType(); }
            @Override public long contentLength() { return body.contentLength(); }
            @Override public BufferedSource source() { return source; }
        };
    }

    static void startDownload(long completedBytes) { remaining = new AtomicLong(OFFLINE_BYTES - completedBytes); }
    static void stopDownload() { remaining = null; }

    static boolean online(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities capabilities = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private MapNetwork() {}
}
