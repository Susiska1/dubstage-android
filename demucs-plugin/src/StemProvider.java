package susiska.dubstage.demucs;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Signature-protected file transport. Only small control messages cross Binder. */
public class StemProvider extends ContentProvider {
    private final AtomicBoolean busy = new AtomicBoolean();
    private File root, model;
    @Override public boolean onCreate() {
        root = new File(getContext().getCacheDir(), "jobs"); root.mkdirs();
        model = new File(getContext().getFilesDir(), ModelActivity.MODEL);
        File[] old = root.listFiles();
        if (old != null) for (File job : old) remove(job);
        return true;
    }
    private static void remove(File job) {
        File[] files = job.listFiles();
        if (files != null) for (File file : files) file.delete();
        job.delete();
    }
    private File job(String id) { return new File(root, UUID.fromString(id).toString()); }
    @Override public Bundle call(String method, String id, Bundle ignored) {
        // ContentProvider.call has no framework read/write permission check.
        getContext().enforceCallingOrSelfPermission("susiska.dubstage.demucs.PROCESS", "DubStage signature required");
        Bundle reply = new Bundle();
        try {
            if (method.equals("status")) reply.putBoolean("ready", model.length() == ModelActivity.SIZE);
            else if (method.equals("create")) {
                File dir = job(id);
                if (!dir.mkdir()) throw new IOException("Cannot create job");
            } else if (method.equals("release")) remove(job(id));
            else if (method.equals("separate")) {
                if (model.length() != ModelActivity.SIZE) throw new IOException("Download the model in DubStage Demucs.");
                if (!busy.compareAndSet(false, true)) throw new IOException("Another clip is being processed.");
                try { Demixer.process(model, job(id)); } finally { busy.set(false); }
            } else throw new IllegalArgumentException("Unknown method");
        } catch (Exception | OutOfMemoryError e) { android.util.Log.e("DubStageDemucs", method, e); reply.putString("error", e.toString()); }
        return reply;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        java.util.List<String> parts = uri.getPathSegments();
        if (parts.size() != 2) throw new FileNotFoundException();
        String name = parts.get(1);
        boolean write = name.equals("input") && mode.equals("w");
        if (!write && !(mode.equals("r") && (name.equals("vocals") || name.equals("instrumental")))) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(new File(job(parts.get(0)), name), write ? ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_WRITE_ONLY : ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri) { return "audio/wav"; }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) { throw new UnsupportedOperationException(); }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
