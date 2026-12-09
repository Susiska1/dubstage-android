package susiska.dubstage;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.util.UUID;
import org.json.JSONObject;

/** Only the document selected in the system picker is available to the app. */
public final class PackFiles {
    static final int IMPORT = 31, EXPORT = 32;
    private final MainActivity activity;
    private final WebView web;
    private OutputStream output;
    private Uri selected;
    private String token;
    PackFiles(MainActivity activity, WebView web) { this.activity = activity; this.web = web; }
    @JavascriptInterface public void pick(boolean save, String filename) {
        activity.runOnUiThread(() -> {
            Intent intent = new Intent(save ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
            String mime = filename.endsWith(".mp4") ? "video/mp4" : "application/octet-stream";
            intent.addCategory(Intent.CATEGORY_OPENABLE).setType(save ? mime : "*/*");
            if (save) intent.putExtra(Intent.EXTRA_TITLE, filename);
            try { activity.startActivityForResult(intent, save ? EXPORT : IMPORT); }
            catch (RuntimeException e) { notifyResult(null, e.getMessage()); }
        });
    }
    synchronized void result(int code, int result, Intent data) {
        close();
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) { notifyResult(null, null); return; }
        selected = data.getData(); token = UUID.randomUUID().toString();
        try {
            if (code == EXPORT) {
                output = activity.getContentResolver().openOutputStream(selected, "wt");
                if (output == null) throw new IOException("Cannot open document");
            }
            notifyResult(token, null);
        } catch (Exception e) { close(); notifyResult(null, e.getMessage()); }
    }
    private void notifyResult(String value, String error) {
        web.evaluateJavascript("window.dubStagePackDocument?.(" + JSONObject.quote(value == null ? "" : value) + "," + JSONObject.quote(error == null ? "" : error) + ")", null);
    }
    synchronized WebResourceResponse read(String key) {
        try {
            if (!key.equals(token) || output != null) throw new FileNotFoundException();
            return new WebResourceResponse("application/octet-stream", null, activity.getContentResolver().openInputStream(selected));
        } catch (Exception e) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null); }
    }
    @JavascriptInterface public synchronized boolean write(String key, String bytes) {
        if (!key.equals(token) || output == null) return false;
        try { output.write(Base64.decode(bytes, Base64.NO_WRAP)); return true; }
        catch (IOException e) { return false; }
    }
    @JavascriptInterface public synchronized boolean finish(String key) { return key.equals(token) && close(); }
    synchronized boolean close() {
        try { if (output != null) output.close(); return true; }
        catch (IOException e) { return false; }
        finally { output = null; selected = null; token = null; }
    }
}
