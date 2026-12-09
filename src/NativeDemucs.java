package susiska.dubstage;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** Transports clip files off the UI thread. The WebView stays on its packaged origin. */
final public class NativeDemucs {
    private static final String PLUGIN = "susiska.dubstage.demucs";
    private static final Uri PROVIDER = Uri.parse("content://" + PLUGIN);
    private final MainActivity activity;
    private final WebView web;
    private final File root;
    NativeDemucs(MainActivity activity, WebView web) {
        this.activity = activity; this.web = web;
        root = new File(activity.getCacheDir(), "demucs"); root.mkdirs();
        File[] old = root.listFiles();
        if (old != null) for (File dir : old) clean(dir);
    }
    private static void clean(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File file : files) file.delete();
        dir.delete();
    }
    private Bundle call(String method, String id) throws IOException {
        Bundle result = activity.getContentResolver().call(PROVIDER, method, id, null);
        if (result == null) throw new IOException("Plugin unavailable");
        if (result.containsKey("error")) throw new IOException(result.getString("error"));
        return result;
    }
    @JavascriptInterface public String pluginStatus() {
        try { return call("status", null).getBoolean("ready") ? "ready" : "download"; }
        catch (Exception e) { return "missing"; }
    }
    @JavascriptInterface public boolean openPlugin(String language) {
        try { activity.startActivity(new Intent().setClassName(PLUGIN, PLUGIN + ".ModelActivity").putExtra("language", language)); return true; }
        catch (ActivityNotFoundException e) { return false; }
    }
    @JavascriptInterface public String begin() {
        String id = UUID.randomUUID().toString();
        return new File(root, id).mkdir() ? id : "";
    }
    private File job(String id) { return new File(root, UUID.fromString(id).toString()); }
    @JavascriptInterface public boolean append(String id, String data) {
        try (OutputStream out = new FileOutputStream(new File(job(id), "input"), true)) {
            out.write(Base64.decode(data, Base64.DEFAULT)); return true;
        } catch (Exception e) { return false; }
    }
    @JavascriptInterface public void release(String id) { clean(job(id)); }
    WebResourceResponse stem(Uri uri) {
        try {
            List<String> parts = uri.getPathSegments();
            if (parts.size() != 3 || !isStem(parts.get(2))) throw new IOException();
            return new WebResourceResponse("audio/wav", null, new FileInputStream(new File(job(parts.get(1)), parts.get(2))));
        } catch (Exception e) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null); }
    }
    private static boolean isStem(String name) { return "vocals".equals(name) || "instrumental".equals(name); }
    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536]; int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
    }
    private static HttpURLConnection connection(URL url, int timeout) throws IOException {
        if (!("http".equals(url.getProtocol()) || "https".equals(url.getProtocol()))) throw new IOException("Use an HTTP or HTTPS server URL.");
        HttpURLConnection c = (HttpURLConnection)url.openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(timeout); c.setInstanceFollowRedirects(false); return c;
    }
    private static String json(HttpURLConnection c) throws Exception {
        boolean ok = c.getResponseCode() / 100 == 2;
        try (InputStream in = ok ? c.getInputStream() : c.getErrorStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (in != null) copy(in, bytes);
            String text = bytes.toString("UTF-8");
            if (!ok) {
                String message = "HTTP " + c.getResponseCode();
                try { message = new JSONObject(text).optString("detail", message); } catch (JSONException ignored) { }
                throw new IOException(message);
            }
            return text;
        } finally { c.disconnect(); }
    }
    @JavascriptInterface public void request(String token, String method, String base, String id, String model) {
        new Thread(() -> {
            String reply = "{}", error = "";
            try {
                if (method.equals("health") || method.equals("models")) reply = json(connection(new URL(base + "/api/" + method), 10000));
                else if (method.equals("local")) local(id);
                else if (method.equals("remote")) remote(id, base, model);
                else throw new IOException("Unknown request");
            } catch (Exception e) { error = e.getMessage() == null ? e.toString() : e.getMessage(); }
            String js = "window.dubStageDemucsResult?.(" + JSONObject.quote(token) + "," + JSONObject.quote(error) + "," + JSONObject.quote(reply) + ")";
            web.post(() -> web.evaluateJavascript(js, null));
        }, "dubstage-demucs").start();
    }
    private void local(String id) throws Exception {
        call("create", id);
        try {
            Uri base = Uri.withAppendedPath(PROVIDER, id);
            ContentResolver resolver = activity.getContentResolver();
            try (InputStream in = new FileInputStream(new File(job(id), "input")); OutputStream out = resolver.openOutputStream(Uri.withAppendedPath(base, "input"))) { copy(in, out); }
            call("separate", id);
            for (String name : new String[]{"vocals", "instrumental"}) {
                try (InputStream in = resolver.openInputStream(Uri.withAppendedPath(base, name)); OutputStream out = new FileOutputStream(new File(job(id), name))) { copy(in, out); }
            }
        } finally { call("release", id); }
    }
    private void remote(String id, String base, String model) throws Exception {
        URL endpoint = new URL(base + "/api/separate");
        HttpURLConnection c = connection(endpoint, 1805000);
        File file = new File(job(id), "input"); String boundary = UUID.randomUUID().toString();
        if (!model.matches("[a-zA-Z0-9_-]+")) throw new IOException("Invalid model");
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n" + model + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"clip.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes("UTF-8");
        byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes("UTF-8");
        JSONObject stems;
        try {
            c.setDoOutput(true); c.setRequestMethod("POST"); c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            c.setFixedLengthStreamingMode(head.length + file.length() + tail.length);
            try (OutputStream out = c.getOutputStream(); InputStream in = new FileInputStream(file)) { out.write(head); copy(in, out); out.write(tail); }
            stems = new JSONObject(json(c)).getJSONObject("stems");
        } finally { c.disconnect(); }
        for (String name : new String[]{"vocals", "instrumental"}) {
            URL url = new URL(endpoint, stems.getString(name));
            if (!endpoint.getAuthority().equals(url.getAuthority()) || !endpoint.getProtocol().equals(url.getProtocol())) throw new IOException("Invalid stem URL");
            HttpURLConnection download = connection(url, 60000);
            try (InputStream in = download.getInputStream(); OutputStream out = new FileOutputStream(new File(job(id), name))) { copy(in, out); }
            finally { download.disconnect(); }
        }
    }
}
