package susiska.dubstage;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;

public final class NativeVoice {
    private final MainActivity activity;
    private final WebView web;
    private final File recording, review;
    private int owner, permissionOwner;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private FileOutputStream reviewOutput;
    private boolean started, ready;
    private int reviewSeek = -1;

    NativeVoice(MainActivity activity, WebView web) {
        this.activity = activity;
        this.web = web;
        recording = new File(activity.getCacheDir(), "dubstage-recording.m4a");
        review = new File(activity.getCacheDir(), "dubstage-review.audio");
    }

    @JavascriptInterface public synchronized void attach(int id) {
        reset();
        owner = id;
    }
    private void emit(int id, String event) {
        web.post(() -> web.evaluateJavascript("window.dubStageVoiceEvent?.(" + id + ",'" + event + "')", null));
    }
    @JavascriptInterface public synchronized void requestMic(int id) {
        if (id != owner) return;
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            emit(id, "granted");
        } else if (permissionOwner == 0) {
            permissionOwner = id;
            activity.runOnUiThread(() -> activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2));
        } else emit(id, "denied");
    }
    synchronized void permissionResult(boolean granted) {
        if (owner == permissionOwner) emit(owner, granted ? "granted" : "denied");
        permissionOwner = 0;
    }
    @JavascriptInterface public synchronized boolean prepare(int id) {
        if (id != owner) return false;
        releaseRecorder();
        try {
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setOutputFile(recording.getPath());
            recorder.setOnErrorListener((source, what, extra) -> recordingError(id, source));
            recorder.prepare();
            return true;
        } catch (IOException | RuntimeException e) { releaseRecorder(); return false; }
    }
    private synchronized void recordingError(int id, MediaRecorder source) {
        if (source == recorder) { releaseRecorder(); emit(id, "error"); }
    }
    @JavascriptInterface public synchronized boolean start(int id) {
        if (id != owner || recorder == null) return false;
        try { recorder.start(); started = true; return true; }
        catch (RuntimeException e) { releaseRecorder(); return false; }
    }
    @JavascriptInterface public synchronized int amplitude(int id) {
        if (id != owner || !started) return 0;
        try { return recorder.getMaxAmplitude(); } catch (RuntimeException e) { return 0; }
    }
    @JavascriptInterface public synchronized long finish(int id) {
        if (id != owner || !started) return 0;
        try { recorder.stop(); return recording.length(); }
        catch (RuntimeException e) { return 0; }
        finally { releaseRecorder(); }
    }
    @JavascriptInterface public synchronized String read(int id, int offset) {
        if (id != owner || offset < 0) return "";
        try (RandomAccessFile input = new RandomAccessFile(recording, "r")) {
            input.seek(offset);
            byte[] buffer = new byte[49152];
            int length = input.read(buffer);
            return length > 0 ? Base64.encodeToString(buffer, 0, length, Base64.NO_WRAP) : "";
        } catch (IOException e) { return ""; }
    }
    @JavascriptInterface public synchronized void discard(int id) {
        if (id == owner) { releaseRecorder(); recording.delete(); }
    }
    private void releaseRecorder() {
        if (recorder != null) recorder.release();
        recorder = null;
        started = false;
    }

    @JavascriptInterface public synchronized boolean beginReview(int id) {
        if (id != owner) return false;
        stopReview(id);
        try { reviewOutput = new FileOutputStream(review); return true; }
        catch (IOException e) { return false; }
    }
    @JavascriptInterface public synchronized boolean append(int id, String data) {
        if (id != owner || reviewOutput == null) return false;
        try { reviewOutput.write(Base64.decode(data, Base64.DEFAULT)); return true; }
        catch (IOException | IllegalArgumentException e) { stopReview(id); return false; }
    }
    @JavascriptInterface public synchronized boolean playReview(int id) {
        if (id != owner || reviewOutput == null) return false;
        try {
            reviewOutput.close();
            reviewOutput = null;
            player = new MediaPlayer();
            player.setDataSource(review.getPath());
            player.setOnPreparedListener(source -> reviewPrepared(id, source));
            player.setOnSeekCompleteListener(this::reviewSeekComplete);
            player.setOnCompletionListener(source -> reviewEnded(id, source, "ended"));
            player.setOnErrorListener((source, what, extra) -> { reviewEnded(id, source, "reviewError"); return true; });
            player.prepareAsync();
            return true;
        } catch (IOException | RuntimeException e) { stopReview(id); return false; }
    }
    private synchronized void reviewPrepared(int id, MediaPlayer source) {
        if (source == player) { ready = true; source.start(); emit(id, "playing"); }
    }
    private synchronized void reviewEnded(int id, MediaPlayer source, String event) {
        if (source == player) { stopReview(id); emit(id, event); }
    }
    @JavascriptInterface public synchronized int position(int id) {
        if (id != owner || !ready) return 0;
        return reviewSeek >= 0 ? reviewSeek : player.getCurrentPosition();
    }
    @JavascriptInterface public synchronized void seek(int id, int ms) {
        if (id == owner && ready) {
            reviewSeek = ms;
            player.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
        }
    }
    private synchronized void reviewSeekComplete(MediaPlayer source) {
        if (source == player) reviewSeek = -1;
    }
    @JavascriptInterface public synchronized void pauseReview(int id, boolean paused) {
        if (id == owner && ready) { if (paused) player.pause(); else player.start(); }
    }
    @JavascriptInterface public synchronized void stopReview(int id) {
        if (id != owner) return;
        ready = false;
        reviewSeek = -1;
        if (player != null) player.release();
        player = null;
        if (reviewOutput != null) try { reviewOutput.close(); } catch (IOException ignored) {}
        reviewOutput = null;
        review.delete();
    }
    synchronized void background() {
        if (owner == 0) return;
        if (recorder != null) { releaseRecorder(); emit(owner, "interrupted"); }
        if (player != null || reviewOutput != null) { stopReview(owner); emit(owner, "ended"); }
    }
    @JavascriptInterface public synchronized void close(int id) { if (id == owner) reset(); }
    synchronized void reset() { discard(owner); stopReview(owner); owner = 0; }
}
