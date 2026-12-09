package susiska.dubstage;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.VideoView;
import android.media.MediaPlayer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

// The bridge accepts video bytes only. Paths and content URIs stay inside Android.
final class NativePlayer {
    private final Activity activity;
    private final WebView web;
    private final FrameLayout pane;
    private final Handler handler = new Handler(android.os.Looper.getMainLooper());
    private VideoView video;
    private MediaController controls;
    private MediaPlayer media;
    private boolean seeking;
    private int owner;
    private File file;
    private FileOutputStream output;
    private String cachedSource;

    NativePlayer(Activity activity, LinearLayout root, WebView web) {
        this.activity = activity;
        this.web = web;
        pane = new FrameLayout(activity);
        pane.setBackgroundColor(Color.BLACK);
        pane.setVisibility(View.GONE);
        root.addView(pane, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    @JavascriptInterface public synchronized boolean begin(int id, String source) {
        owner = id;
        if (source.equals(cachedSource) && file != null) return true;
        discardFile();
        try {
            file = new File(activity.getCacheDir(), "dubstage-preview.media");
            output = new FileOutputStream(file);
        } catch (IOException e) { discardFile(); }
        return false;
    }

    @JavascriptInterface public synchronized boolean append(int id, String data) {
        if (id != owner || output == null) return false;
        try { output.write(Base64.decode(data, Base64.DEFAULT)); return true; }
        catch (IOException | IllegalArgumentException e) { discardFile(); return false; }
    }

    @JavascriptInterface public synchronized void open(int id, String source, boolean withControls, int accent, String seekLabel) {
        if (id != owner) return;
        try {
            if (file == null) throw new IOException();
            if (output != null) output.close();
            output = null;
            cachedSource = source;
        } catch (IOException e) { discardFile(); command(id, () -> emit(id, "error", 0)); return; }
        String path = file.getAbsolutePath();
        command(id, () -> {
            resetView();
            viewOwner = id;
            video = new VideoView(activity) {
                @Override public void seekTo(int ms) {
                    if (media == null) super.seekTo(ms);
                    else media.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
                }
            };
            pane.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            pane.setVisibility(View.VISIBLE);
            if (withControls) {
                controls = new PreviewController(activity, accent, seekLabel);
                video.setMediaController(controls);
            }
            video.setOnPreparedListener(player -> {
                if (!owns(id)) return;
                media = player;
                player.setOnSeekCompleteListener(sourcePlayer -> {
                    if (owns(id) && media == sourcePlayer) {
                        seeking = false;
                        emit(id, "time", sourcePlayer.getCurrentPosition());
                        if (controls != null && controls.isShowing()) controls.show();
                    }
                });
                emit(id, "ready", video.getDuration());
            });
            video.setOnCompletionListener(player -> {
                if (owns(id) && media == player) {
                    handler.removeCallbacks(tick);
                    emit(id, "ended", video.getDuration());
                }
            });
            video.setOnErrorListener((player, what, extra) -> {
                if (owns(id)) { handler.removeCallbacks(tick); emit(id, "error", 0); }
                return true;
            });
            video.setVideoPath(path);
        });
    }

    private synchronized boolean owns(int id) { return id == owner; }
    private void command(int id, Runnable action) {
        activity.runOnUiThread(() -> { if (owns(id)) action.run(); });
    }
    private void emit(int id, String event, int ms) {
        web.evaluateJavascript("window.dubStageVideoEvent?.(" + id + ",'" + event + "'," + ms + ")", null);
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (video == null || media == null) return;
            if (!seeking) emit(viewOwner, "time", video.getCurrentPosition());
            handler.postDelayed(this, 100);
        }
    };
    private int viewOwner;
    @JavascriptInterface public void play(int id, boolean muted) {
        command(id, () -> {
            if (media == null) { emit(id, "error", 0); return; }
            media.setVolume(muted ? 0 : 1, muted ? 0 : 1);
            video.start();
            viewOwner = id;
            emit(id, "play", video.getCurrentPosition());
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 100);
        });
    }
    @JavascriptInterface public void pause(int id) {
        command(id, () -> {
            handler.removeCallbacks(tick);
            if (media != null) { video.pause(); emit(id, "pause", video.getCurrentPosition()); }
        });
    }
    @JavascriptInterface public void seek(int id, int ms) {
        command(id, () -> {
            if (media != null) {
                seeking = true;
                media.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
            }
        });
    }
    @JavascriptInterface public synchronized void close(int id) {
        if (!owns(id)) return;
        owner = 0;
        if (cachedSource == null) discardFile();
        activity.runOnUiThread(() -> { if (viewOwner == id) resetView(); });
    }
    private void resetView() {
        handler.removeCallbacks(tick);
        if (controls != null) controls.hide();
        controls = null;
        seeking = false;
        if (video != null) video.stopPlayback();
        media = null;
        video = null;
        pane.removeAllViews();
        pane.setVisibility(View.GONE);
    }
    private void discardFile() {
        if (output != null) try { output.close(); } catch (IOException ignored) {}
        output = null;
        if (file != null) file.delete();
        file = null;
        cachedSource = null;
    }
    void suspend() {
        if (video != null && media != null) {
            video.pause(); handler.removeCallbacks(tick); emit(viewOwner, "suspend", video.getCurrentPosition());
        }
    }
    synchronized void destroy() { owner = 0; resetView(); discardFile(); }
}
