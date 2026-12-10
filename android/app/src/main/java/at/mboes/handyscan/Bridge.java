package at.mboes.handyscan;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/** Von der Web-App aus erreichbar als window.HandyscanAndroid (nur über bridge.js benutzt). */
public class Bridge {
    private final MainActivity act;
    private volatile boolean busy;
    private final Map<String, Uri> uris = new HashMap<>();
    private final Map<String, OutputStream> outs = new HashMap<>();
    private int next = 1;

    Bridge(MainActivity a) {
        act = a;
    }

    boolean isBusy() {
        return busy;
    }

    @JavascriptInterface
    public void setBusy(boolean on) {
        if (on == busy) return;
        busy = on;
        if (on) ScanService.start(act);
        else ScanService.finish(act);
    }

    @JavascriptInterface
    public void progress(String text, int percent) {
        if (busy) ScanService.update(act, text, percent);
    }

    private static String mime(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    @JavascriptInterface
    public synchronized String saveBegin(String filename) {
        try {
            ContentResolver cr = act.getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, filename);
            cv.put(MediaStore.Downloads.MIME_TYPE, mime(filename));
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Handyscan");
            cv.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (u == null) return null;
            OutputStream o = cr.openOutputStream(u);
            if (o == null) return null;
            String id = String.valueOf(next++);
            uris.put(id, u);
            outs.put(id, o);
            return id;
        } catch (Exception e) {
            Log.e("Handyscan", "saveBegin", e);
            return null;
        }
    }

    @JavascriptInterface
    public synchronized boolean saveChunk(String id, String b64) {
        try {
            outs.get(id).write(Base64.decode(b64, Base64.DEFAULT));
            return true;
        } catch (Exception e) {
            Log.e("Handyscan", "saveChunk", e);
            return false;
        }
    }

    @JavascriptInterface
    public synchronized String saveEnd(String id) {
        Uri u = uris.remove(id);
        OutputStream o = outs.remove(id);
        try {
            o.close();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.IS_PENDING, 0);
            act.getContentResolver().update(u, cv, null, null);
            act.runOnUiThread(() -> Toast.makeText(act, "Gespeichert in Download/Handyscan", Toast.LENGTH_LONG).show());
            return u.toString();
        } catch (Exception e) {
            Log.e("Handyscan", "saveEnd", e);
            try { act.getContentResolver().delete(u, null, null); } catch (Exception ignored) {}
            return null;
        }
    }
}
