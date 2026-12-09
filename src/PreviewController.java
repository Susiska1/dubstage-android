package susiska.dubstage;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.MediaController;
import android.widget.SeekBar;

/** Keeps Android's transport buttons and timestamps, with a frame-synced seek bar. */
final class PreviewController extends MediaController {
    private final int accent;
    private final String label;
    private MediaPlayerControl player;
    private SeekBar slider;
    private boolean dragging;
    private int pending = -1;
    private long seekTime;

    PreviewController(Context context, int accent, String label) {
        super(context);
        this.accent = accent;
        this.label = label;
    }

    @Override public void setMediaPlayer(MediaPlayerControl player) {
        super.setMediaPlayer(player);
        this.player = player;
    }

    private SeekBar findSlider(View view) {
        if (view instanceof SeekBar) return (SeekBar) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                SeekBar found = findSlider(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    @Override public void setAnchorView(View view) {
        super.setAnchorView(view);
        SeekBar stock = findSlider(this);
        if (stock == null) return;
        // MediaController updates its own bar once a second. Keep its reference private to it.
        ViewGroup row = (ViewGroup) stock.getParent();
        int index = row.indexOfChild(stock);
        row.removeView(stock);
        slider = new SeekBar(getContext());
        slider.setBackground(null);
        slider.setSplitTrack(false);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
        slider.setContentDescription(label);
        row.addView(slider, index, stock.getLayoutParams());
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; show(0); }
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser && !dragging) seek(value);
            }
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                seek(bar.getProgress());
                show();
            }
        });
    }

    private void seek(int ms) {
        if (player == null) return;
        pending = ms;
        seekTime = android.os.SystemClock.uptimeMillis();
        player.seekTo(ms);
    }

    private final Runnable refresh = new Runnable() {
        public void run() {
            if (slider == null || !isShowing() || player == null) return;
            int duration = player.getDuration();
            if (!dragging && duration > 0) {
                int position = player.getCurrentPosition();
                if (pending < 0 || Math.abs(position - pending) < 250 || android.os.SystemClock.uptimeMillis() - seekTime > 800) {
                    pending = -1;
                    slider.setMax(duration);
                    slider.setProgress(position);
                }
            }
            if (player.isPlaying() || pending >= 0) postOnAnimation(this);
            else postDelayed(this, 100);
        }
    };

    @Override public void show(int timeout) {
        super.show(timeout);
        removeCallbacks(refresh);
        refresh.run();
    }

    @Override public void hide() {
        removeCallbacks(refresh);
        dragging = false;
        super.hide();
    }
}
