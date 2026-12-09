package susiska.dubstage;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import java.io.IOException;

public class MainActivity extends Activity {
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private WebView web;
    private NativePlayer player;
    private NativeVoice voice;
    private PackFiles packFiles;
    private ValueCallback<Uri[]> picker;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        player = new NativePlayer(this, root, web);
        root.addView(web, new android.widget.LinearLayout.LayoutParams(-1, 0, 2));
        NativeNavigation navigation = new NativeNavigation(this, root, web);
        web.addJavascriptInterface(navigation, "DubStageNavigation");
        setContentView(root);
        web.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(player, "DubStageVideo");
        voice = new NativeVoice(this, web);
        web.addJavascriptInterface(voice, "DubStageVoice");
        NativeDemucs demucs = new NativeDemucs(this, web);
        web.addJavascriptInterface(demucs, "DubStageDemucs");
        packFiles = new PackFiles(this, web);
        web.addJavascriptInterface(packFiles, "DubStagePackFiles");
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !request.getUrl().toString().startsWith(ORIGIN + "/");
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (!request.getUrl().toString().startsWith(ORIGIN + "/")) return null;
                String path = request.getUrl().getPath().substring(1);
                if (path.startsWith("pack-document/")) return packFiles.read(path.substring("pack-document/".length()));
                if (path.startsWith("demucs-result/")) return demucs.stem(request.getUrl());
                if (path.contains("..")) return new WebResourceResponse("text/plain", "UTF-8", null);
                if (request.isForMainFrame()) path = "index.html";
                String mime = path.endsWith(".js") ? "application/javascript" : path.endsWith(".css") ? "text/css" : path.endsWith(".svg") ? "image/svg+xml" : path.endsWith(".json") ? "application/json" : "text/html";
                try { return new WebResourceResponse(mime, "UTF-8", getAssets().open(path)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                Intent choose = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");
                try { startActivityForResult(choose, 1); }
                catch (android.content.ActivityNotFoundException e) { picker.onReceiveValue(null); picker = null; }
                return true;
            }
        });
        web.loadUrl(ORIGIN + "/");
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == 2) voice.permissionResult(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED);
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == PackFiles.IMPORT || code == PackFiles.EXPORT) packFiles.result(code, result, data);
        if (code == 1 && picker != null) {
            picker.onReceiveValue(result == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
            picker = null;
        }
    }
    @Override protected void onPause() { player.suspend(); super.onPause(); }
    @Override protected void onStop() { voice.background(); super.onStop(); }
    @Override protected void onDestroy() { packFiles.close(); voice.reset(); player.destroy(); web.destroy(); super.onDestroy(); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
}
