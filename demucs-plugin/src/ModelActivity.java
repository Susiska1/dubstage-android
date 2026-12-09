package susiska.dubstage.demucs;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;

public class ModelActivity extends Activity {
    static final String MODEL = "htdemucs.onnx";
    static final long SIZE = 165612636L;
    private static final String URL_MODEL = "https://huggingface.co/StemSplitio/htdemucs-onnx/resolve/d54ed9eb60e258ea82131c6ee14578628816456a/htdemucs_fp16weights.onnx";
    private static final String HASH = "d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a";
    private static volatile int progress = -1;
    private static volatile String error = "";
    private TextView status;
    private Button download;
    private boolean visible;
    private boolean ru;
    private final Runnable refresh = new Runnable() { public void run() {
        if (!visible) return;
        boolean ready = new File(getFilesDir(), MODEL).length() == SIZE;
        status.setText(ready ? text("Модель готова. Откройте клип в DubStage и нажмите «Разделить на телефоне».", "Model ready. Open a clip in DubStage and choose Separate on phone.") : progress >= 0 ? text("Загрузка и проверка", "Downloading and verifying") + " · " + progress + "%" : error);
        download.setVisibility(ready || progress >= 0 ? View.GONE : View.VISIBLE);
        status.postDelayed(this, 400);
    }};
    private String text(String russian, String english) { return ru ? russian : english; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ru = "ru".equals(getIntent().getStringExtra("language")) || (getIntent().getStringExtra("language") == null && "ru".equals(Locale.getDefault().getLanguage()));
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this); title.setText("DubStage Demucs"); title.setTextSize(26); layout.addView(title);
        TextView info = new TextView(this); info.setText(text("HTDemucs · 158 МиБ. После загрузки разделение работает без интернета.", "HTDemucs · 158 MiB. Once downloaded, separation works offline.")); layout.addView(info);
        download = new Button(this); download.setText(text("Скачать модель", "Download model")); layout.addView(download);
        status = new TextView(this); layout.addView(status);
        Button back = new Button(this); back.setText(text("Готово", "Done")); back.setOnClickListener(v -> finish()); layout.addView(back);
        download.setOnClickListener(v -> startDownload()); setContentView(layout);
    }
    @Override protected void onResume() { super.onResume(); visible = true; refresh.run(); }
    @Override protected void onPause() { visible = false; status.removeCallbacks(refresh); super.onPause(); }
    private void startDownload() {
        if (progress >= 0) return;
        progress = 0; error = "";
        File dir = getFilesDir();
        new Thread(() -> {
            File part = new File(dir, MODEL + ".part");
            try {
                URLConnection connection = new URL(URL_MODEL).openConnection();
                connection.setConnectTimeout(20000); connection.setReadTimeout(60000);
                MessageDigest hash = MessageDigest.getInstance("SHA-256");
                long count = 0;
                try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                    byte[] chunk = new byte[65536]; int n;
                    while ((n = in.read(chunk)) != -1) {
                        count += n;
                        if (count > SIZE) throw new IOException("Unexpected model size");
                        hash.update(chunk, 0, n); out.write(chunk, 0, n); progress = (int)(100 * count / SIZE);
                    }
                }
                StringBuilder hex = new StringBuilder();
                for (byte b : hash.digest()) hex.append(String.format(Locale.ROOT, "%02x", b));
                if (count != SIZE || !HASH.contentEquals(hex)) throw new IOException("Model verification failed");
                if (!part.renameTo(new File(dir, MODEL))) throw new IOException("Cannot save model");
            } catch (Exception e) { error = text("Не удалось скачать модель. ", "Download failed. ") + e.getMessage(); }
            finally { part.delete(); progress = -1; }
        }, "model-download").start();
    }
}
