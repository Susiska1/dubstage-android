package susiska.dubstage;

import android.graphics.Color;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.graphics.drawable.StateListDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class NativeNavigation {
    private static final int INK = 0xfff2ebf7, MUTED = 0xffc9c2cf, BAR = 0xff131313;
    private static final String[] ROUTES = {"/", "/record", "/settings"};
    private final MainActivity activity;
    private final WebView web;
    private final LinearLayout library, list;
    private final ScrollView scroll;
    private final LinearLayout[] tabs = new LinearLayout[3];
    private final ImageView[] icons = new ImageView[3];
    private final View indicator;

    private final TextView[] captions = new TextView[3];
    private int selectedTab, primary = 0xffd3baff, onPrimary = 0xff38146b, container = 0xff553385, card = 0xff302739;
    private String heading = "Мои паки", createLabel = "Создать пак", editLabel = "Редактировать клипы";
    private boolean russian = true;

    NativeNavigation(MainActivity activity, LinearLayout root, WebView web) {
        this.activity = activity;
        this.web = web;
        library = column();
        library.setBackgroundColor(0xff17121e);
        library.setVisibility(View.GONE);
        root.addView(library, new LinearLayout.LayoutParams(-1, 0, 2));
        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        library.addView(scroll);
        list = column();
        list.setPadding(dp(20), dp(24), dp(20), dp(16));
        scroll.addView(list);

        FrameLayout barFrame = new FrameLayout(activity);
        barFrame.setBackgroundColor(BAR);
        root.addView(barFrame, -1, -2);
        indicator = new View(activity);
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        barFrame.addView(indicator, dp(64), dp(34));
        LinearLayout bar = new LinearLayout(activity);
        bar.setBaselineAligned(false);
        bar.setPadding(0, dp(6), 0, dp(6));
        barFrame.addView(bar, -1, -2);
        activity.getWindow().setNavigationBarColor(BAR);
        String[] labels = {"Главная", "Паки", "Настройки"};
        int[] images = {R.drawable.home, R.drawable.packs, R.drawable.settings};
        for (int i = 0; i < tabs.length; i++) {
            String route = ROUTES[i];
            LinearLayout tab = tabs[i] = column();
            tab.setGravity(Gravity.CENTER);
            tab.setDefaultFocusHighlightEnabled(false);
            tab.setContentDescription(labels[i]);
            tab.setFocusable(true);
            tab.setOnClickListener(v -> navigate(route));
            tab.setBackground(buttonBackground(Color.TRANSPARENT, 24));
            bar.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
            ImageView icon = icons[i] = new ImageView(activity);
            icon.setImageResource(images[i]);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(14), dp(4), dp(14), dp(4));
            icon.setColorFilter(0xffdedede);
            tab.addView(icon, dp(64), dp(34));
            TextView label = captions[i] = text(labels[i], 14, 0xffdedede);
            label.setGravity(Gravity.CENTER);
            label.setIncludeFontPadding(false);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setPadding(dp(2), dp(3), dp(2), dp(2));
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            medium(label);
            tab.addView(label, -1, -2);
        }
        bar.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) positionIndicator(false);
        });
        select(0);
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    private TextView text(String value, int size, int color) {
        TextView label = new TextView(activity);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }
    private void medium(TextView view) { view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }
    private StateListDrawable buttonBackground(int color, int radius) {
        int pressed = color == Color.TRANSPARENT ? 0x36000000 : Color.rgb(Color.red(color) * 2 / 3, Color.green(color) * 2 / 3, Color.blue(color) * 2 / 3);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(pressed, radius));
        GradientDrawable focus = shape(color, radius);
        focus.setStroke(dp(2), primary);
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{}, shape(color, radius));
        return states;
    }
    boolean usesRussian() { return russian; }
    @JavascriptInterface public void appearance(String json) {
        try {
            JSONObject value = new JSONObject(json);
            JSONArray labels = value.getJSONArray("tabs");
            int accent = Color.parseColor(value.getString("primary"));
            int ink = Color.parseColor(value.getString("onPrimary"));
            int indicator = Color.parseColor(value.getString("container"));
            int surface = Color.parseColor(value.getString("surface"));
            int row = Color.parseColor(value.getString("card"));
            activity.runOnUiThread(() -> {
                primary = accent;
                onPrimary = ink;
                container = indicator;
                card = row;
                russian = "ru".equals(value.optString("language"));
                heading = value.optString("packs");
                createLabel = value.optString("create");
                editLabel = value.optString("edit");
                library.setBackgroundColor(surface);
                for (int i = 0; i < tabs.length; i++) {
                    String name = labels.optString(i);
                    captions[i].setText(name);
                    tabs[i].setContentDescription(name);
                    tabs[i].setBackground(buttonBackground(Color.TRANSPARENT, 24));
                }
                select(selectedTab);
            });
        } catch (JSONException | IllegalArgumentException ignored) { }
    }
    private void navigate(String route) {
        web.evaluateJavascript("window.dubStageNavigate?.(" + JSONObject.quote(route) + ")", null);
    }
    private void select(int selected) {
        boolean changed = selectedTab != selected;
        selectedTab = selected;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setSelected(i == selected);
        }
        indicator.setBackground(shape(container, 24));
        positionIndicator(changed);
    }
    private void positionIndicator(boolean animate) {
        View tab = tabs[selectedTab], icon = icons[selectedTab];
        float target = tab.getLeft() + icon.getLeft();
        indicator.animate().cancel();
        indicator.setTranslationY(tab.getTop() + icon.getTop());
        if (animate && tab.isLaidOut() && ValueAnimator.areAnimatorsEnabled()) {
            indicator.animate().translationX(target).setDuration(270).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            indicator.setTranslationX(target);
        }
    }
    @JavascriptInterface public void route(String path) {
        activity.runOnUiThread(() -> {
            boolean show = "/record".equals(path);
            int next = "/settings".equals(path) ? 2 : ("/".equals(path) || "/info".equals(path)) ? 0 : 1;
            library.setVisibility(show ? View.VISIBLE : View.GONE);
            web.setVisibility(show ? View.GONE : View.VISIBLE);
            select(next);
        });
    }
    @JavascriptInterface public void packs(String json, String status) {
        try {
            JSONArray packs = new JSONArray(json);
            activity.runOnUiThread(() -> render(packs, status));
        } catch (JSONException ignored) { }
    }
    private void render(JSONArray packs, String status) {
        list.removeAllViews();
        TextView title = text(heading, 32, INK);
        medium(title);
        list.addView(title);
        Button create = new Button(activity);
        create.setText(createLabel);
        create.setBackgroundTintList(null);
        create.setDefaultFocusHighlightEnabled(false);
        create.setAllCaps(false);
        create.setTextColor(onPrimary);
        create.setBackground(buttonBackground(primary, 28));
        create.setOnClickListener(v -> navigate("/create"));
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-2, -2);
        action.setMargins(0, dp(12), 0, dp(18));
        create.setPadding(dp(22), 0, dp(22), 0);
        LinearLayout actions = new LinearLayout(activity);
        list.addView(actions, action);
        actions.addView(create);
        Button importPack = actionButton(russian ? "Импорт" : "Import", R.drawable.pack_import, container, INK);
        importPack.setOnClickListener(v -> packAction("import", ""));
        addAction(actions, importPack);
        if (!status.isEmpty()) list.addView(text(status, 16, MUTED));
        for (int i = 0; i < packs.length(); i++) {
            JSONObject pack = packs.optJSONObject(i);
            if (pack != null) addCard(pack);
        }
        scroll.scrollTo(0, 0);
    }
    private Button actionButton(String label, int icon, int fill, int ink) {
        Button button = new Button(activity);
        button.setText(label);
        button.setAllCaps(false);
        medium(button);
        button.setTextColor(ink);
        button.setBackgroundTintList(null);
        button.setBackground(buttonBackground(fill, 24));
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        android.graphics.drawable.Drawable mark = activity.getDrawable(icon).mutate();
        mark.setTint(ink);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(mark, null, null, null);
        button.setCompoundDrawablePadding(dp(6));
        return button;
    }
    private void addAction(LinearLayout group, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(48));
        params.setMarginStart(dp(6));
        group.addView(button, params);
    }
    private void addCard(JSONObject pack) {
        String id = Uri.encode(pack.optString("id"));
        String title = pack.optString("title");
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout cardView = column();
        cardView.setBackground(shape(card, 28));
        row.setPadding(0, 0, dp(8), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        list.addView(cardView, params);
        cardView.addView(row);
        LinearLayout open = column();
        open.setPadding(dp(20), dp(18), dp(8), dp(18));
        open.setBackground(buttonBackground(card, 28));
        open.setFocusable(true);
        open.setDefaultFocusHighlightEnabled(false);
        open.setContentDescription(title + ", " + pack.optString("detail"));
        open.setOnClickListener(v -> navigate("/record/session?packId=" + id));
        row.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
        TextView name = text(title, 20, INK);
        medium(name);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        open.addView(name);
        open.addView(text(pack.optString("detail"), 14, MUTED));
        ImageButton edit = new ImageButton(activity);
        edit.setImageResource(R.drawable.edit);
        edit.setColorFilter(primary);
        edit.setBackgroundTintList(null);
        edit.setDefaultFocusHighlightEnabled(false);
        edit.setBackground(buttonBackground(container, 18));
        edit.setContentDescription(editLabel + ": " + title);
        edit.setOnClickListener(v -> navigate("/create/clips?edit=1&packId=" + id));
        row.addView(edit, dp(48), dp(48));
        LinearLayout actions = new LinearLayout(activity);
        actions.setPadding(dp(8), 0, dp(8), dp(10));
        cardView.addView(actions);
        Button export = actionButton(russian ? "Экспорт" : "Export", R.drawable.pack_export, container, INK);
        export.setOnClickListener(v -> packAction("export", pack.optString("id")));
        addAction(actions, export);
        Button remove = actionButton(russian ? "Удалить" : "Delete", R.drawable.pack_delete, 0xff503038, 0xffffc0c3);
        remove.setOnClickListener(v -> new android.app.AlertDialog.Builder(activity).setTitle(russian ? "Удалить пак?" : "Delete pack?")
                    .setMessage(title + "\n" + (russian ? "Видео, клипы, дубли и дорожки будут удалены." : "The video, clips, takes and stems will be deleted."))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(russian ? "Удалить" : "Delete", (dialog, which) -> packAction("delete", pack.optString("id"))).show());
        addAction(actions, remove);
    }
    private void packAction(String action, String id) {
        web.evaluateJavascript("window.dubStagePackAction?.(" + JSONObject.quote(action) + "," + JSONObject.quote(id) + ")", null);
    }
}
