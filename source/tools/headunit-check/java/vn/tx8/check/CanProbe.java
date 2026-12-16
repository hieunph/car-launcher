package vn.tx8.check;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** FYT subscriptions only. The module's command transaction is never called. */
final class CanProbe implements ServiceConnection {
    static final String SERVER = "com.syu.ms";
    static final String TOOLKIT = "com.syu.ipc.IRemoteToolkit";
    static final String MODULE = "com.syu.ipc.IRemoteModule";
    static final String CALLBACK = "com.syu.ipc.IModuleCallback";
    private static final int[] CAN_INITIAL = {1037,1000,1001,1002,1003,1004,1005,1018};
    private static final int[] MAIN = {1,4,7,12,13,14,15,16,17,18,19,20,21,22,23,27,
        31,32,33,34,40,41,43,46,50,55,62,69,72,75,79,81,83};
    private final Context context;
    private final CaptureLog log;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("tx8-can-observe");
    private final Handler worker;
    private final Runnable timeout = () -> stop("Hết thời gian thiết lập đọc CAN qua MainServer");
    private final Runnable deadline = () -> stop("Đã hết 3 phút ghi CAN");
    private volatile boolean active = true;
    private boolean bound;
    private int uid, liveLimit, liveCursor, snapshotCursor;
    private Channel canLive, canSnapshot, mainLive, mainSnapshot;

    CanProbe(Context context, CaptureLog log) {
        this.context = context;
        this.log = log;
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    boolean active() { return active; }

    @SuppressWarnings("deprecation") void start() {
        try {
            PackageManager packages = context.getPackageManager();
            ApplicationInfo server = packages.getApplicationInfo(SERVER,0);
            if ((server.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0
                || server.uid != 1000 || packages.checkSignatures("android",SERVER) != PackageManager.SIGNATURE_MATCH) {
                stop("MainServer không khớp dịch vụ hệ thống FYT đã đối chiếu");
                return;
            }
            uid = server.uid;
            int version = packages.getPackageInfo(SERVER,0).versionCode;
            liveLimit = version == 2126081711 ? 1200 : 256;
            log.plan(version,liveLimit);
            log.status("Đang kết nối MainServer FYT…");
            Intent request = new Intent("com.syu.ms.toolkit")
                .setComponent(new ComponentName(SERVER,"app.ToolkitService"));
            bound = context.bindService(request,this,Context.BIND_AUTO_CREATE);
            if (bound) main.postDelayed(timeout,8000);
            else stop("Firmware không mở dịch vụ ToolkitService cho APK chẩn đoán");
        } catch (PackageManager.NameNotFoundException e) {
            stop("Thiết bị chưa có MainServer FYT");
        } catch (SecurityException e) {
            stop("Firmware từ chối quyền kết nối MainServer");
        } catch (RuntimeException e) {
            stop("Không kết nối được MainServer");
        }
    }

    @Override public void onServiceConnected(ComponentName name, IBinder toolkit) {
        if (!active) return;
        worker.post(() -> openChannels(toolkit));
    }

    private void openChannels(IBinder toolkit) {
        if (!active) return;
        try {
            IBinder can = findModule(toolkit,7);
            canLive = new Channel(can,uid,7,false,log);
            canSnapshot = new Channel(can,uid,7,true,log);
            for (int code : CAN_INITIAL) canSnapshot.subscribe(code);
            try {
                IBinder platform = findModule(toolkit,0);
                mainLive = new Channel(platform,uid,0,false,log);
                mainSnapshot = new Channel(platform,uid,0,true,log);
                for (int code : MAIN) {
                    mainLive.subscribe(code);
                    mainSnapshot.subscribe(code);
                }
            } catch (RemoteException | RuntimeException e) {
                log.mainUnavailable();
            }
            log.status("Đang đăng ký dữ liệu CAN. Chờ dòng “Đang ghi bản tin CAN”…");
            registerLiveBatch();
        } catch (RemoteException | RuntimeException e) {
            fail("Không đọc được module CAN qua giao thức FYT");
        }
    }

    private void registerLiveBatch() {
        if (!active) return;
        try {
            int end = Math.min(liveCursor+40,liveLimit);
            while (liveCursor < end && active) canLive.subscribe(liveCursor++);
            if (liveLimit == 256 && liveCursor == liveLimit)
                for (int code : CAN_INITIAL) canLive.subscribe(code);
            if (liveCursor < liveLimit) worker.postDelayed(this::registerLiveBatch,35);
            else registerSnapshotBatch();
        } catch (RemoteException | RuntimeException e) { fail("MainServer ngắt khi đăng ký CAN"); }
    }

    private void registerSnapshotBatch() {
        if (!active) return;
        try {
            if ((log.profile() & 65535) == 273) {
                int end = Math.min(snapshotCursor+40,224);
                while (snapshotCursor < end && active) canSnapshot.subscribe(snapshotCursor++);
                if (snapshotCursor < 224) {
                    worker.postDelayed(this::registerSnapshotBatch,35);
                    return;
                }
            }
            worker.postDelayed(this::beginObservation,200);
        } catch (RemoteException | RuntimeException e) { fail("Không hoàn tất đọc giá trị ban đầu từ CAN"); }
    }

    private void beginObservation() {
        if (!active) return;
        canSnapshot.close();
        if (mainSnapshot != null) mainSnapshot.close();
        if (!active) return;
        log.ready();
        main.removeCallbacks(timeout);
        main.postDelayed(deadline,180_000);
    }

    private void fail(String reason) { main.post(() -> stop(reason)); }
    @Override public void onServiceDisconnected(ComponentName name) { stop("Mất kết nối MainServer"); }
    @Override public void onBindingDied(ComponentName name) { stop("Dịch vụ MainServer đã khởi động lại"); }
    @Override public void onNullBinding(ComponentName name) { stop("Dịch vụ MainServer từ chối liên kết"); }

    void stop(String reason) {
        if (!active) return;
        active = false;
        log.finish(reason);
        main.removeCallbacks(timeout);
        main.removeCallbacks(deadline);
        unbind();
        worker.removeCallbacksAndMessages(null);
        worker.post(() -> {
            for (Channel channel : new Channel[]{canSnapshot,mainSnapshot,canLive,mainLive})
                if (channel != null) channel.close();
            thread.quitSafely();
        });
    }

    private void unbind() {
        if (!bound) return;
        bound = false;
        try { context.unbindService(this); } catch (IllegalArgumentException ignored) {}
    }

    static IBinder findModule(IBinder toolkit,int id) throws RemoteException {
        if (!TOOLKIT.equals(toolkit.getInterfaceDescriptor())) throw new SecurityException("Wrong toolkit");
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(TOOLKIT);
            data.writeInt(id);
            if (!toolkit.transact(1,data,reply,0)) throw new RemoteException("Unknown module");
            reply.readException();
            IBinder result = reply.readStrongBinder();
            if (result == null || !MODULE.equals(result.getInterfaceDescriptor())) throw new RemoteException("Wrong module");
            return result;
        } finally { data.recycle(); reply.recycle(); }
    }

    static final class Channel {
        private final IBinder remote;
        private final Binder callback;
        private final Set<Integer> registered = ConcurrentHashMap.newKeySet();
        private final boolean snapshot;
        private final CaptureLog log;
        private volatile boolean closed;

        Channel(IBinder remote,int uid,int module,boolean snapshot,CaptureLog log) {
            this.remote=remote;
            this.snapshot=snapshot;
            this.log=log;
            callback = new Binder() {
                @Override protected boolean onTransact(int transaction, Parcel data, Parcel reply,int flags)
                    throws RemoteException {
                    if (transaction == INTERFACE_TRANSACTION) {
                        if (reply != null) reply.writeString(CALLBACK);
                        return true;
                    }
                    if (transaction != 1) return super.onTransact(transaction,data,reply,flags);
                    if (Binder.getCallingUid() != uid) throw new SecurityException("Unexpected callback UID");
                    data.enforceInterface(CALLBACK);
                    if (closed || data.dataAvail()<16 || data.dataAvail()>32768) return true;
                    int code;
                    int[] ints;
                    float[] floats;
                    String[] strings;
                    try {
                        code=data.readInt();
                        if (!registered.contains(code)) return true;
                        ints=data.createIntArray();
                        floats=data.createFloatArray();
                        strings=data.createStringArray();
                        if (data.dataAvail()!=0) return true;
                    } catch (RuntimeException malformed) { return true; }
                    log.record(module,code,snapshot,ints,floats,strings);
                    return true;
                }
            };
        }

        void subscribe(int code) throws RemoteException {
            if (closed || !registered.add(code)) return;
            try {
                transact(3,code);
                log.subscribed();
            } catch (RemoteException | RuntimeException error) {
                registered.remove(code);
                throw error;
            }
        }

        void close() {
            closed = true;
            for (int code : new ArrayList<>(registered)) {
                registered.remove(code);
                try { transact(4,code); } catch (RemoteException | RuntimeException ignored) {}
            }
        }

        private void transact(int operation,int code) throws RemoteException {
            Parcel data = Parcel.obtain();
            try {
                data.writeInterfaceToken(MODULE);
                data.writeStrongBinder(callback);
                data.writeInt(code);
                if (operation == 3) data.writeInt(snapshot ? 1 : 0);
                if (!remote.transact(operation,data,null,IBinder.FLAG_ONEWAY)) throw new RemoteException("CAN subscription refused");
            } finally { data.recycle(); }
        }
    }
}
