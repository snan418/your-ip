package com.yourip.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.os.Bundle;
import android.text.Editable;
import android.text.Layout;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.ViewGroup;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String TAG = "YourIp";
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private static final String PREFS = "appearance";
    private static final String PREF_THEME_MODE = "theme_mode";
    private static final String SHORTCUT_PREFS = "shortcuts";
    private static final String PREF_IMPORTED = "imported_packages";
    private static final String GOOGLE_SERVICES_PACKAGE = "com.google.android.gms";
    private static final int CARD_LABEL = 0xFFC5D6FF;

    private enum ThemeMode { SYSTEM, LIGHT, DARK }

    // Palette resolved from the current theme mode in applyPalette().
    private ThemeMode themeMode = ThemeMode.SYSTEM;
    private boolean dark;
    private int background;
    private int ink;
    private int muted;
    private int blue;
    private int surface;
    private int surfaceStroke;
    private int dividerColor;
    private int markerBackground;
    private int pinTint;
    private int segmentBackground;
    private int addressStart;
    private int addressEnd;
    private int copyBackground;

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean loading;
    private boolean lookupFinished;
    private String statusMessage;
    private IpLookup.Result current;
    private TextView address;
    private TextView country;
    private TextView region;
    private TextView city;
    private TextView network;
    private TextView status;
    private Button copy;
    private Button refreshButton;
    private ImageButton homeRefreshButton;
    private LinearLayout importedList;
    private LinearLayout importedGrid;
    private final List<View> gridCells = new ArrayList<>();
    private final List<View> listRows = new ArrayList<>();
    private StretchToggle googleSwitch;
    private boolean updatingGoogleSwitch;
    private boolean settingsOpen;
    private final List<String> importedPackages = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        themeMode = loadThemeMode();
        loadImportedPackages();
        applyPalette(isSystemDark(getResources().getConfiguration()));
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme_Light);
        getWindow().setBackgroundDrawable(new ColorDrawable(background));
        View screen = createScreen();
        setContentView(screen);
        // Android 11 requires the window decor before it can provide an insets controller.
        setupInsets(screen);
        restoreState();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Following the system: rebuild in the new palette, keeping the result.
        if (themeMode == ThemeMode.SYSTEM && isSystemDark(newConfig) != dark) {
            rebuildScreen();
        }
    }

    private ThemeMode loadThemeMode() {
        String value = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(PREF_THEME_MODE, ThemeMode.SYSTEM.name());
        try {
            return ThemeMode.valueOf(value);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return ThemeMode.SYSTEM;
        }
    }

    private static boolean isSystemDark(Configuration config) {
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyPalette(boolean systemDark) {
        dark = themeMode == ThemeMode.DARK
                || (themeMode == ThemeMode.SYSTEM && systemDark);
        if (dark) {
            background = 0xFF0B1220;
            ink = 0xFFEAF0FF;
            muted = 0xFFA9B8D6;
            blue = 0xFF3563E6;
            surface = 0xFF16213A;
            surfaceStroke = 0xFF2A3B63;
            dividerColor = 0xFF26365C;
            markerBackground = 0xFF22345E;
            pinTint = 0xFF8FB0FF;
            segmentBackground = 0xFF141F38;
            addressStart = 0xFF13294F;
            addressEnd = 0xFF21407A;
            copyBackground = 0xFF2A4A86;
        } else {
            background = 0xFFF2F5FC;
            ink = 0xFF15213A;
            muted = 0xFF505F7A;
            blue = 0xFF214CC9;
            surface = 0xFFFFFFFF;
            surfaceStroke = 0xFFDDE5F5;
            dividerColor = 0xFFE9EEF7;
            markerBackground = 0xFFE9EFFF;
            pinTint = 0xFF214CC9;
            segmentBackground = 0xFFE6ECF9;
            addressStart = 0xFFFFFFFF;
            addressEnd = 0xFFFFFFFF;
            copyBackground = 0xFFE6ECF9;
        }
    }

    private void setThemeMode(ThemeMode mode) {
        if (mode == themeMode) {
            return;
        }
        themeMode = mode;
        SharedPreferences.Editor editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        editor.putString(PREF_THEME_MODE, mode.name());
        editor.apply();
        rebuildScreen();
    }

    private void rebuildScreen() {
        applyPalette(isSystemDark(getResources().getConfiguration()));
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme_Light);
        getWindow().setBackgroundDrawable(new ColorDrawable(background));
        View screen = createScreen();
        setContentView(screen);
        setupInsets(screen);
        restoreState();
    }

    /** Re-applies the lookup state to freshly built views after a theme change. */
    private void restoreState() {
        if (loading) {
            showAddress(R.string.loading);
            showDetails(null);
            showStatus(null);
            setRefreshButtonState(true);
            return;
        }
        setRefreshButtonState(false);
        if (current != null) {
            showDetails(current);
            if (address != null) {
                address.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                address.setTextSize(current.ip.length() > 23 ? 21 : 31);
                address.setText(current.ip);
            }
            if (copy != null) {
                copy.setEnabled(true);
                copy.setAlpha(1);
            }
            showStatus(statusMessage);
        } else if (lookupFinished) {
            showDetails(null);
            showAddress(R.string.unavailable);
            showStatus(statusMessage);
        } else {
            showDetails(null);
            showAddress(R.string.loading);
            showStatus(null);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshGoogleSwitch();
        refreshImportedApps();
        refresh();
    }

    @Override
    public void onBackPressed() {
        if (settingsOpen) {
            settingsOpen = false;
            rebuildScreen();
            return;
        }
        super.onBackPressed();
    }

    private void setRefreshButtonState(boolean refreshing) {
        if (refreshButton != null) {
            refreshButton.setText(refreshing ? R.string.refreshing : R.string.refresh);
            refreshButton.setContentDescription(
                    getString(refreshing ? R.string.loading : R.string.refresh_lookup));
            refreshButton.setEnabled(!refreshing);
            refreshButton.setAlpha(refreshing ? 0.72f : 1);
        }
        if (homeRefreshButton != null) {
            homeRefreshButton.setEnabled(!refreshing);
            homeRefreshButton.setAlpha(refreshing ? 0.4f : 1);
        }
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private View createScreen() {
        address = null;
        copy = null;
        refreshButton = null;
        homeRefreshButton = null;
        status = null;
        country = null;
        region = null;
        city = null;
        network = null;
        importedList = null;
        importedGrid = null;
        googleSwitch = null;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(background);

        LinearLayout page = new LinearLayout(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), dp(560));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LinearLayout brand = horizontal();
        brand.setPadding(dp(22), dp(16), dp(22), dp(10));
        if (settingsOpen) {
            Button back = iconButton("‹", 30);
            back.setContentDescription(getString(R.string.back));
            back.setOnClickListener(view -> {
                settingsOpen = false;
                rebuildScreen();
            });
            brand.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView title = text(25, ink, BOLD);
            title.setText(R.string.settings);
            LinearLayout.LayoutParams titleLayout =
                    new LinearLayout.LayoutParams(0, WRAP, 1);
            titleLayout.setMarginStart(dp(4));
            brand.addView(title, titleLayout);
        } else {
            ImageView logo = icon(R.drawable.ic_launcher);
            brand.addView(logo, new LinearLayout.LayoutParams(dp(43), dp(43)));
            TextView title = text(25, ink, BOLD);
            title.setText(R.string.app_name);
            LinearLayout.LayoutParams titleLayout =
                    new LinearLayout.LayoutParams(0, WRAP, 1);
            titleLayout.setMarginStart(dp(12));
            brand.addView(title, titleLayout);
            ImageButton settings = imageIconButton(R.drawable.ic_settings);
            settings.setContentDescription(getString(R.string.settings));
            settings.setOnClickListener(view -> {
                settingsOpen = true;
                rebuildScreen();
            });
            brand.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        page.addView(brand, new LinearLayout.LayoutParams(MATCH, WRAP));

        ScrollView scroll = new ScrollView(this);
        page.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout content = vertical();
        content.setPadding(dp(22), dp(4), dp(22), dp(22));
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));

        if (settingsOpen) {
            addSection(content, appearanceCard(), 0);
            addSection(content, addressCard(), 14);

            status = text(12, muted, Typeface.DEFAULT);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            status.setGravity(Gravity.CENTER);
            status.setVisibility(View.GONE);
            addSection(content, status, 9);

            addSection(content, importedAppsCard(), 14);

            TextView version = text(12, muted, Typeface.DEFAULT);
            version.setGravity(Gravity.CENTER);
            version.setText(getString(R.string.version, versionName()));
            addSection(content, version, 16);

            TextView signature = text(12, muted, Typeface.DEFAULT);
            signature.setGravity(Gravity.CENTER);
            signature.setText(R.string.designed_by);
            addSection(content, signature, 4);
        } else {
            addSection(content, locationCard(), 0);
            addSection(content, quickOpenCard(), 14);
            addSection(content, myAppsGridCard(), 14);
        }
        elasticEntrance(content);
        return root;
    }

    // DawnUI "Elastic" micro-interactions, reimplemented natively:
    // squash on press, spring overshoot on release.
    private void elasticPress(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    v.animate().scaleX(0.94f).scaleY(0.9f).setDuration(90)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(340)
                            .setInterpolator(new OvershootInterpolator(3.2f)).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private void elasticPop(View view) {
        if (view == null) {
            return;
        }
        view.setScaleX(0.82f);
        view.setScaleY(0.82f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(420)
                .setInterpolator(new OvershootInterpolator(2.6f)).start();
    }

    private void elasticEntrance(LinearLayout content) {
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(26));
            child.setScaleX(0.97f);
            child.setScaleY(0.97f);
            child.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                    .setStartDelay(i * 65L).setDuration(460)
                    .setInterpolator(new OvershootInterpolator(1.5f)).start();
        }
    }

    // DawnUI "Stretch Toggle" + "Ink Switch": the knob elongates while it
    // travels and the track floods with colour behind it, then settles.
    private final class StretchToggle extends View {
        private boolean checked;
        private float fraction;
        private ValueAnimator animator;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        StretchToggle() {
            super(MainActivity.this);
            setClickable(true);
            setFocusable(true);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(dp(58), dp(34));
        }

        boolean isCheckedState() {
            return checked;
        }

        void setCheckedState(boolean value, boolean animate) {
            checked = value;
            float target = value ? 1f : 0f;
            if (animator != null) {
                animator.cancel();
            }
            if (!animate) {
                fraction = target;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(fraction, target);
            animator.setDuration(380);
            animator.setInterpolator(new OvershootInterpolator(1.8f));
            animator.addUpdateListener(a -> {
                fraction = (Float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float radius = h / 2f;
            int off = dark ? 0xFF2A3A5F : 0xFFC9D4EC;
            paint.setColor(lerpColor(off, blue, clamp01(fraction)));
            canvas.drawRoundRect(0, 0, w, h, radius, radius, paint);
            float knob = h - dp(6);
            float stretch = (float) Math.sin(Math.PI * clamp01(fraction)) * dp(13);
            float travel = w - knob - dp(6);
            float left = dp(3) + travel * fraction - stretch * fraction;
            float right = left + knob + stretch;
            right = Math.min(right, w - dp(3));
            left = Math.max(left, dp(3));
            paint.setColor(Color.WHITE);
            paint.setShadowLayer(dp(2), 0, dp(1), 0x33000000);
            canvas.drawRoundRect(left, dp(3), right, h - dp(3),
                    (h - dp(6)) / 2f, (h - dp(6)) / 2f, paint);
            paint.clearShadowLayer();
        }

        private float clamp01(float value) {
            return Math.max(0f, Math.min(1f, value));
        }

        private int lerpColor(int from, int to, float t) {
            int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
            int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
            int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
            return Color.rgb(r, g, b);
        }
    }

    private Button iconButton(String glyph, float size) {
        Button button = new Button(this);
        button.setText(glyph);
        button.setTextSize(size);
        button.setTextColor(ink);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1A000000),
                null, mask));
        elasticPress(button);
        return button;
    }

    private ImageButton imageIconButton(int drawableRes) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(drawableRes);
        button.setColorFilter(ink);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1A000000),
                null, mask));
        elasticPress(button);
        return button;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException missing) {
            return "";
        }
    }

    private View appearanceCard() {
        LinearLayout card = surfaceCard();
        TextView label = text(18, ink, BOLD);
        label.setText(R.string.appearance);
        addSection(card, label, 0);
        addSection(card, themeSwitch(), 12);
        return card;
    }

    private View themeSwitch() {
        FrameLayout segment = new FrameLayout(this);
        segment.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable segmentBg = rounded(segmentBackground, 14);
        if (dark) {
            segmentBg.setStroke(dp(1), surfaceStroke);
        }
        segment.setBackground(segmentBg);
        segment.setContentDescription(getString(R.string.appearance));

        View indicator = new View(this);
        indicator.setBackground(rounded(blue, 11));
        segment.addView(indicator, new FrameLayout.LayoutParams(0, dp(40)));

        LinearLayout options = horizontal();
        segment.addView(options, new FrameLayout.LayoutParams(MATCH, WRAP));
        ThemeMode[] modes = {ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK};
        int[] labels = {R.string.theme_system, R.string.theme_light, R.string.theme_dark};
        Button[] buttons = new Button[3];
        for (int i = 0; i < 3; i++) {
            buttons[i] = themeOption(options, modes[i], labels[i]);
        }
        int selected = themeMode == ThemeMode.SYSTEM ? 0
                : themeMode == ThemeMode.LIGHT ? 1 : 2;
        segment.post(() -> placeIndicator(segment, indicator, selected, false));
        for (int i = 0; i < 3; i++) {
            final int index = i;
            buttons[i].setOnClickListener(view -> {
                if (modes[index] == themeMode) {
                    elasticPop(view);
                    return;
                }
                for (int j = 0; j < 3; j++) {
                    buttons[j].setTextColor(j == index ? Color.WHITE : muted);
                }
                placeIndicator(segment, indicator, index, true);
                segment.postDelayed(() -> setThemeMode(modes[index]), 300);
            });
        }
        return segment;
    }

    private void placeIndicator(FrameLayout segment, View indicator,
                                int index, boolean animate) {
        int inner = segment.getWidth() - dp(8);
        if (inner <= 0) {
            return;
        }
        int width = inner / 3;
        FrameLayout.LayoutParams layout =
                (FrameLayout.LayoutParams) indicator.getLayoutParams();
        layout.width = width;
        layout.topMargin = dp(4);
        indicator.setLayoutParams(layout);
        float targetX = dp(4) + width * index;
        if (!animate) {
            indicator.setTranslationX(targetX);
            return;
        }
        indicator.animate().cancel();
        indicator.setScaleX(1.28f);
        indicator.animate().translationX(targetX).scaleX(1f)
                .setDuration(380)
                .setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    private Button themeOption(LinearLayout options, ThemeMode mode, int label) {
        boolean selected = themeMode == mode;
        Button option = new Button(this);
        option.setText(label);
        option.setTextSize(14);
        option.setTextColor(selected ? Color.WHITE : muted);
        option.setTypeface(selected ? MEDIUM : Typeface.DEFAULT);
        option.setAllCaps(false);
        option.setMinHeight(dp(40));
        option.setMinimumHeight(dp(40));
        option.setMinWidth(0);
        option.setMinimumWidth(0);
        option.setPadding(dp(6), dp(4), dp(6), dp(4));
        option.setStateListAnimator(null);
        option.setSelected(selected);
        option.setContentDescription(getString(selected
                ? R.string.theme_option_selected : R.string.theme_option,
                getString(label)));
        option.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F214CC9),
                null, rounded(Color.WHITE, 11)));
        elasticPress(option);
        options.addView(option, new LinearLayout.LayoutParams(0, WRAP, 1));
        return option;
    }

    private View quickOpenCard() {
        LinearLayout card = surfaceCard();
        LinearLayout row = horizontal();
        TextView name = text(16, ink, MEDIUM);
        name.setText(R.string.google_services);
        row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));

        googleSwitch = new StretchToggle();
        googleSwitch.setContentDescription(getString(R.string.google_services));
        // No animation on tap: jump to system settings first, and let
        // onStart -> refreshGoogleSwitch play the elastic animation when
        // the user comes back with the real new state.
        googleSwitch.setOnClickListener(view -> openGoogleServices());
        row.addView(googleSwitch, new LinearLayout.LayoutParams(WRAP, WRAP));
        addSection(card, row, 0);
        refreshGoogleSwitch();
        return card;
    }

    private void refreshGoogleSwitch() {
        if (googleSwitch == null) {
            return;
        }
        boolean installed = true;
        boolean enabled = false;
        try {
            ApplicationInfo info = getPackageManager()
                    .getApplicationInfo(GOOGLE_SERVICES_PACKAGE, 0);
            enabled = info.enabled;
        } catch (PackageManager.NameNotFoundException missing) {
            installed = false;
        }
        boolean state = installed && enabled;
        if (state != googleSwitch.isCheckedState()) {
            // Returning from system settings with a new state: wait a beat
            // so the elastic animation plays in full view, not mid-transition.
            googleSwitch.postDelayed(
                    () -> googleSwitch.setCheckedState(state, true), 380);
        } else {
            googleSwitch.setCheckedState(state, false);
        }
        googleSwitch.setEnabled(installed);
        googleSwitch.setAlpha(installed ? 1f : 0.4f);
    }

    private View myAppsGridCard() {
        LinearLayout card = surfaceCard();
        TextView label = text(18, ink, BOLD);
        label.setText(R.string.my_apps);
        addSection(card, label, 0);
        importedGrid = vertical();
        addSection(card, importedGrid, 8);
        populateImportedGrid();
        return card;
    }

    private void populateImportedGrid() {
        if (importedGrid == null) {
            return;
        }
        importedGrid.removeAllViews();
        gridCells.clear();
        if (importedPackages.isEmpty()) {
            TextView empty = text(13, muted, Typeface.DEFAULT);
            empty.setText(R.string.imported_empty_home);
            empty.setPadding(0, dp(6), 0, dp(2));
            importedGrid.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }
        PackageManager pm = getPackageManager();
        List<String> packages = new ArrayList<>(importedPackages);
        for (int start = 0; start < packages.size(); start += 4) {
            LinearLayout row = horizontal();
            row.setGravity(Gravity.TOP);
            for (int i = 0; i < 4; i++) {
                if (start + i < packages.size()) {
                    row.addView(desktopCell(pm, packages.get(start + i), start + i),
                            new LinearLayout.LayoutParams(0, WRAP, 1));
                } else {
                    row.addView(new View(this),
                            new LinearLayout.LayoutParams(0, WRAP, 1));
                }
            }
            importedGrid.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
    }

    private View desktopCell(PackageManager pm, String pkg, int index) {
        String label = pkg;
        Drawable icon = pm.getDefaultActivityIcon();
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            label = pm.getApplicationLabel(info).toString();
            icon = pm.getApplicationIcon(info);
        } catch (PackageManager.NameNotFoundException missing) {
            // Keep the cell; it can be removed from Settings.
        }
        final String appLabel = label;

        LinearLayout cell = vertical();
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(4), dp(10), dp(4), dp(10));
        cell.setBackground(cellBackground());
        cell.setContentDescription(getString(R.string.open_app, appLabel));
        cell.setOnClickListener(view -> launchApp(pkg));
        attachDragReorder(cell, index, true);
        gridCells.add(cell);

        ImageView iconView = new ImageView(this);
        iconView.setImageDrawable(icon);
        iconView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(iconView, new LinearLayout.LayoutParams(dp(52), dp(52)));

        TextView name = text(12, ink, Typeface.DEFAULT);
        name.setText(appLabel);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLayout =
                new LinearLayout.LayoutParams(MATCH, WRAP);
        nameLayout.topMargin = dp(6);
        cell.addView(name, nameLayout);
        return cell;
    }

    private RippleDrawable cellBackground() {
        return new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F214CC9),
                rounded(Color.TRANSPARENT, 16), rounded(Color.WHITE, 16));
    }

    // Long-press a cell/row, drag it to a new slot, release to drop.
    // Touch is handled manually so the drag stream is never stolen:
    // the parent ScrollView may still intercept a plain scroll before the
    // long-press fires (we then get ACTION_CANCEL and stand down).
    private void attachDragReorder(View cell, int index, boolean grid) {
        final float[] downRaw = new float[2];
        final boolean[] dragging = {false};
        final int[] target = {index};
        final Runnable[] longPress = new Runnable[1];
        longPress[0] = () -> {
            dragging[0] = true;
            target[0] = index;
            cell.getParent().requestDisallowInterceptTouchEvent(true);
            // No bringToFront(): in a LinearLayout it reorders the child
            // to the end of the row. Elevation alone lifts it visually.
            cell.setZ(dp(6));
            cell.setScaleX(1.06f);
            cell.setScaleY(1.06f);
            cell.setElevation(dp(6));
            cell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        };
        cell.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRaw[0] = event.getRawX();
                    downRaw[1] = event.getRawY();
                    dragging[0] = false;
                    view.postDelayed(longPress[0], 350);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging[0]) {
                        if (Math.abs(event.getRawX() - downRaw[0]) > dp(12)
                                || Math.abs(event.getRawY() - downRaw[1]) > dp(12)) {
                            view.removeCallbacks(longPress[0]);
                        }
                        return true;
                    }
                    view.setTranslationX(grid ? event.getRawX() - downRaw[0] : 0);
                    view.setTranslationY(event.getRawY() - downRaw[1]);
                    int newTarget = grid
                            ? dragTargetIndex(event.getRawX(), event.getRawY())
                            : listTargetIndex(event.getRawY());
                    if (newTarget != target[0]) {
                        highlightCell(target[0], grid, false);
                        target[0] = newTarget;
                        highlightCell(target[0], grid, true);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    view.removeCallbacks(longPress[0]);
                    if (!dragging[0]) {
                        view.performClick();
                        return true;
                    }
                    finishDrag(view, index, target[0], grid);
                    dragging[0] = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(longPress[0]);
                    if (dragging[0]) {
                        finishDrag(view, index, index, grid);
                        dragging[0] = false;
                    }
                    return true;
                default:
                    return true;
            }
        });
    }

    private void finishDrag(View view, int index, int target, boolean grid) {
        highlightCell(target, grid, false);
        view.setTranslationX(0);
        view.setTranslationY(0);
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.setElevation(0);
        view.setZ(0);
        if (target != index
                && index < importedPackages.size()
                && target < importedPackages.size()) {
            String moved = importedPackages.remove(index);
            importedPackages.add(target, moved);
            saveImportedPackages();
            populateImportedGrid();
            populateImportedApps();
            List<View> cells = grid ? gridCells : listRows;
            if (target < cells.size()) {
                elasticPop(cells.get(target));
            }
        }
    }

    private int dragTargetIndex(float rawX, float rawY) {
        if (importedGrid == null || gridCells.isEmpty()) {
            return 0;
        }
        int[] location = new int[2];
        importedGrid.getLocationOnScreen(location);
        int cellWidth = Math.max(1, importedGrid.getWidth() / 4);
        int cellHeight = Math.max(1, gridCells.get(0).getHeight());
        int col = (int) ((rawX - location[0]) / cellWidth);
        int row = (int) ((rawY - location[1]) / cellHeight);
        col = Math.max(0, Math.min(3, col));
        row = Math.max(0, row);
        return Math.min(row * 4 + col, importedPackages.size() - 1);
    }

    private int listTargetIndex(float rawY) {
        if (importedList == null || listRows.isEmpty()) {
            return 0;
        }
        int[] location = new int[2];
        importedList.getLocationOnScreen(location);
        int rowHeight = Math.max(1, importedList.getHeight() / listRows.size());
        int row = (int) ((rawY - location[1]) / rowHeight);
        return Math.max(0, Math.min(row, importedPackages.size() - 1));
    }

    private void highlightCell(int index, boolean grid, boolean highlighted) {
        List<View> cells = grid ? gridCells : listRows;
        if (index < 0 || index >= cells.size()) {
            return;
        }
        cells.get(index).setBackground(highlighted
                ? rounded(dark ? 0xFF22345E : 0xFFE9EFFF, grid ? 16 : 12)
                : cellBackground());
    }

    private View importedAppsCard() {
        LinearLayout card = surfaceCard();
        LinearLayout header = horizontal();
        TextView label = text(18, ink, BOLD);
        label.setText(R.string.my_apps);
        header.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
        Button add = button(R.string.add_apps, 0, blue, 0x33FFFFFF, 14);
        add.setTextSize(13);
        add.setOnClickListener(view -> showAppPicker());
        header.addView(add, new LinearLayout.LayoutParams(WRAP, WRAP));
        addSection(card, header, 0);

        importedList = vertical();
        addSection(card, importedList, 6);
        populateImportedApps();
        return card;
    }

    private LinearLayout surfaceCard() {
        LinearLayout card = vertical();
        GradientDrawable cardBackground = rounded(surface, 21);
        cardBackground.setStroke(dp(1), surfaceStroke);
        card.setBackground(cardBackground);
        card.setPadding(dp(17), dp(17), dp(17), dp(17));
        return card;
    }

    private void openGoogleServices() {
        // vivo's "谷歌基础服务管理" switch page cannot be deep-linked
        // (non-exported), so open the Accounts page where its entry lives.
        try {
            startActivity(new Intent(Settings.ACTION_SYNC_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (ActivityNotFoundException ignoredAgain) {
            }
        }
    }

    private void loadImportedPackages() {
        importedPackages.clear();
        String saved = getSharedPreferences(SHORTCUT_PREFS, MODE_PRIVATE)
                .getString(PREF_IMPORTED, "");
        if (saved == null || saved.isEmpty()) {
            return;
        }
        for (String pkg : saved.split("\n")) {
            String trimmed = pkg.trim();
            if (!trimmed.isEmpty() && !importedPackages.contains(trimmed)) {
                importedPackages.add(trimmed);
            }
        }
    }

    private void saveImportedPackages() {
        StringBuilder joined = new StringBuilder();
        for (String pkg : importedPackages) {
            if (joined.length() > 0) {
                joined.append('\n');
            }
            joined.append(pkg);
        }
        getSharedPreferences(SHORTCUT_PREFS, MODE_PRIVATE).edit()
                .putString(PREF_IMPORTED, joined.toString()).apply();
    }

    private void refreshImportedApps() {
        populateImportedApps();
    }

    private void populateImportedApps() {
        listRows.clear();
        populateImportedGrid();
        if (importedList == null) {
            return;
        }
        importedList.removeAllViews();
        if (importedPackages.isEmpty()) {
            TextView empty = text(13, muted, Typeface.DEFAULT);
            empty.setText(R.string.imported_empty);
            empty.setPadding(0, dp(8), 0, dp(2));
            importedList.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }
        PackageManager pm = getPackageManager();
        List<String> packages = new ArrayList<>(importedPackages);
        for (int i = 0; i < packages.size(); i++) {
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(dividerColor);
                importedList.addView(divider, new LinearLayout.LayoutParams(MATCH, dp(1)));
            }
            importedList.addView(importedAppRow(pm, packages.get(i), i),
                    new LinearLayout.LayoutParams(MATCH, WRAP));
        }
    }

    private View importedAppRow(PackageManager pm, String pkg, int index) {
        String label = pkg;
        Drawable icon = pm.getDefaultActivityIcon();
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            label = pm.getApplicationLabel(info).toString();
            icon = pm.getApplicationIcon(info);
        } catch (PackageManager.NameNotFoundException missing) {
            // Keep the row so the user can still remove it.
        }
        final String appLabel = label;

        LinearLayout row = horizontal();
        row.setPadding(dp(4), dp(9), dp(2), dp(9));
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F214CC9),
                rounded(Color.TRANSPARENT, 12), rounded(Color.WHITE, 12)));
        row.setContentDescription(getString(R.string.open_app, appLabel));
        row.setOnClickListener(view -> launchApp(pkg));
        attachDragReorder(row, index, false);
        listRows.add(row);

        ImageView iconView = new ImageView(this);
        iconView.setImageDrawable(icon);
        iconView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(iconView, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout texts = vertical();
        TextView name = text(16, ink, MEDIUM);
        name.setText(appLabel);
        name.setSingleLine(true);
        texts.addView(name, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView packageName = text(11, muted, Typeface.DEFAULT);
        packageName.setText(pkg);
        packageName.setSingleLine(true);
        texts.addView(packageName, new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams textsLayout = new LinearLayout.LayoutParams(0, WRAP, 1);
        textsLayout.setMarginStart(dp(12));
        row.addView(texts, textsLayout);

        Button remove = new Button(this);
        remove.setText("×");
        remove.setTextSize(20);
        remove.setTextColor(muted);
        remove.setAllCaps(false);
        remove.setMinWidth(dp(44));
        remove.setMinimumWidth(dp(44));
        remove.setMinHeight(dp(44));
        remove.setMinimumHeight(dp(44));
        remove.setPadding(0, 0, 0, 0);
        remove.setStateListAnimator(null);
        remove.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F214CC9),
                rounded(Color.TRANSPARENT, 12), rounded(Color.WHITE, 12)));
        remove.setContentDescription(getString(R.string.remove_app, appLabel));
        remove.setOnClickListener(view -> removeImportedApp(pkg, appLabel));
        row.addView(remove, new LinearLayout.LayoutParams(WRAP, WRAP));
        return row;
    }

    private void launchApp(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            Toast.makeText(this, R.string.app_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException failure) {
            Toast.makeText(this, R.string.app_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void removeImportedApp(String pkg, String label) {
        importedPackages.remove(pkg);
        saveImportedPackages();
        populateImportedApps();
        Toast.makeText(this, getString(R.string.removed_app, label), Toast.LENGTH_SHORT).show();
    }

    private static final class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;

        AppEntry(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
        }
    }

    private List<AppEntry> loadLaunchableApps() {
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(launcher, 0);
        Set<String> seen = new HashSet<>();
        List<AppEntry> entries = new ArrayList<>();
        for (ResolveInfo info : resolved) {
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) {
                continue;
            }
            String label = info.loadLabel(pm).toString();
            Drawable icon;
            try {
                icon = pm.getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException missing) {
                icon = pm.getDefaultActivityIcon();
            }
            entries.add(new AppEntry(label, pkg, icon));
        }
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(entries, (a, b) -> {
            int byLabel = collator.compare(a.label, b.label);
            return byLabel != 0 ? byLabel : a.packageName.compareTo(b.packageName);
        });
        return entries;
    }

    private void showAppPicker() {
        Toast.makeText(this, R.string.loading_apps, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<AppEntry> entries = loadLaunchableApps();
            runOnUiThread(() -> {
                if (!isDestroyed()) {
                    showAppPickerDialog(entries);
                }
            });
        }).start();
    }

    private void showAppPickerDialog(List<AppEntry> entries) {
        Set<String> selected = new LinkedHashSet<>(importedPackages);
        List<AppEntry> filtered = new ArrayList<>(entries);

        LinearLayout container = vertical();
        container.setPadding(dp(20), dp(12), dp(20), 0);

        EditText search = new EditText(this);
        search.setHint(R.string.search_apps);
        search.setSingleLine(true);
        search.setTextColor(ink);
        search.setHintTextColor(muted);
        search.setTextSize(15);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setBackground(rounded(segmentBackground, 12));
        container.addView(search, new LinearLayout.LayoutParams(MATCH, WRAP));

        ListView list = new ListView(this);
        list.setDivider(new ColorDrawable(dividerColor));
        list.setDividerHeight(dp(1));
        BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return filtered.size();
            }

            @Override
            public AppEntry getItem(int position) {
                return filtered.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                AppEntry entry = getItem(position);
                LinearLayout row = horizontal();
                row.setPadding(dp(6), dp(9), dp(6), dp(9));
                ImageView iconView = new ImageView(MainActivity.this);
                iconView.setImageDrawable(entry.icon);
                iconView.setImportantForAccessibility(
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(iconView, new LinearLayout.LayoutParams(dp(40), dp(40)));
                TextView name = text(16, ink, Typeface.DEFAULT);
                name.setText(entry.label);
                name.setSingleLine(true);
                LinearLayout.LayoutParams nameLayout =
                        new LinearLayout.LayoutParams(0, WRAP, 1);
                nameLayout.setMarginStart(dp(12));
                row.addView(name, nameLayout);
                CheckBox check = new CheckBox(MainActivity.this);
                check.setChecked(selected.contains(entry.packageName));
                check.setFocusable(false);
                check.setClickable(false);
                check.setImportantForAccessibility(
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(check, new LinearLayout.LayoutParams(WRAP, WRAP));
                row.setContentDescription(entry.label);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry entry = filtered.get(position);
            if (!selected.remove(entry.packageName)) {
                selected.add(entry.packageName);
            }
            adapter.notifyDataSetChanged();
        });
        LinearLayout.LayoutParams listLayout =
                new LinearLayout.LayoutParams(MATCH, dp(420));
        listLayout.topMargin = dp(10);
        container.addView(list, listLayout);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                String query = text.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (AppEntry entry : entries) {
                    if (query.isEmpty()
                            || entry.label.toLowerCase(Locale.ROOT).contains(query)
                            || entry.packageName.toLowerCase(Locale.ROOT).contains(query)) {
                        filtered.add(entry);
                    }
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable text) {
            }
        });

        new AlertDialog.Builder(this)
                .setTitle(R.string.picker_title)
                .setView(container)
                .setPositiveButton(R.string.done, (dialog, which) -> {
                    importedPackages.clear();
                    for (AppEntry entry : entries) {
                        if (selected.contains(entry.packageName)) {
                            importedPackages.add(entry.packageName);
                        }
                    }
                    saveImportedPackages();
                    populateImportedApps();
                    Toast.makeText(this,
                            getString(R.string.imported_count, importedPackages.size()),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private View addressCard() {
        LinearLayout card = new AddressCard();
        GradientDrawable addressBackground = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{addressStart, addressEnd});
        addressBackground.setCornerRadius(dp(23));
        if (!dark) {
            addressBackground.setStroke(dp(1), surfaceStroke);
        }
        card.setBackground(addressBackground);
        card.setClipToOutline(true);
        card.setPadding(dp(21), dp(18), dp(18), dp(21));

        LinearLayout header = horizontal();
        TextView label = text(15, dark ? CARD_LABEL : muted, MEDIUM);
        label.setText(R.string.public_ip);
        header.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
        copy = button(R.string.copy, R.drawable.ic_copy, copyBackground, 0x33FFFFFF, 14);
        copy.setTextSize(13);
        if (!dark) {
            copy.setTextColor(ink);
            copy.setCompoundDrawableTintList(ColorStateList.valueOf(ink));
        }
        copy.setContentDescription(getString(R.string.copy_ip));
        copy.setOnClickListener(view -> copyAddress());
        header.addView(copy, new LinearLayout.LayoutParams(WRAP, WRAP));
        addSection(card, header, 0);

        address = text(30, dark ? Color.WHITE : ink, BOLD);
        address.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setGravity(Gravity.START);
        addSection(card, address, 10);

        refreshButton = button(R.string.refresh, 0, blue, 0x33FFFFFF, 14);
        refreshButton.setContentDescription(getString(R.string.refresh_lookup));
        refreshButton.setOnClickListener(view -> refresh());
        addSection(card, refreshButton, 14);
        return card;
    }

    private View locationCard() {
        LinearLayout card = vertical();
        GradientDrawable cardBackground = rounded(surface, 21);
        cardBackground.setStroke(dp(1), surfaceStroke);
        card.setBackground(cardBackground);
        card.setPadding(dp(17), dp(17), dp(17), dp(7));

        LinearLayout header = horizontal();
        ImageView marker = icon(R.drawable.ic_pin);
        marker.setColorFilter(pinTint);
        marker.setPadding(dp(4), dp(4), dp(4), dp(4));
        header.addView(marker, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView label = text(18, ink, BOLD);
        label.setText(R.string.ip_location);
        if (Build.VERSION.SDK_INT >= 28) {
            label.setAccessibilityHeading(true);
        }
        LinearLayout.LayoutParams labelLayout = new LinearLayout.LayoutParams(0, WRAP, 1);
        labelLayout.setMarginStart(dp(10));
        header.addView(label, labelLayout);
        homeRefreshButton = imageIconButton(R.drawable.ic_refresh);
        homeRefreshButton.setContentDescription(getString(R.string.refresh_lookup));
        homeRefreshButton.setOnClickListener(view -> refresh());
        header.addView(homeRefreshButton, new LinearLayout.LayoutParams(dp(42), dp(42)));
        addSection(card, header, 0);

        LinearLayout places = horizontal();
        places.setGravity(Gravity.TOP);
        country = placeColumn(places, R.string.country, 0);
        region = placeColumn(places, R.string.region, 12);
        addSection(card, places, 13);

        city = detailRow(card, R.string.city, true);
        network = detailRow(card, R.string.network, false);
        return card;
    }

    private TextView placeColumn(LinearLayout parent, int label, int startMargin) {
        LinearLayout column = vertical();
        TextView heading = text(12, muted, MEDIUM);
        heading.setText(label);
        addSection(column, heading, 0);

        TextView value = text(24, ink, BOLD);
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addSection(column, value, 4);

        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, WRAP, 1);
        layout.setMarginStart(dp(startMargin));
        parent.addView(column, layout);
        return value;
    }

    private TextView detailRow(LinearLayout card, int label, boolean first) {
        if (!first) {
            View divider = new View(this);
            divider.setBackgroundColor(dividerColor);
            card.addView(divider, new LinearLayout.LayoutParams(MATCH, dp(1)));
        }
        LinearLayout row = horizontal();
        row.setMinimumHeight(dp(47));
        row.setPadding(0, dp(8), 0, dp(8));
        TextView key = text(13, muted, Typeface.DEFAULT);
        key.setText(label);
        row.addView(key, new LinearLayout.LayoutParams(0, WRAP, 2));

        TextView value = text(15, ink, MEDIUM);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valueLayout = new LinearLayout.LayoutParams(0, WRAP, 3);
        valueLayout.setMarginStart(dp(10));
        row.addView(value, valueLayout);
        addSection(card, row, first ? 8 : 0);
        return value;
    }

    private void refresh() {
        if (loading) {
            return;
        }
        if (homeRefreshButton != null) {
            homeRefreshButton.animate().cancel();
            homeRefreshButton.setRotation(0);
            homeRefreshButton.animate().rotation(360f).setDuration(620)
                    .setInterpolator(new OvershootInterpolator(1.2f)).start();
        }
        loading = true;
        lookupFinished = false;
        statusMessage = null;
        current = null;
        showAddress(R.string.loading);
        showDetails(null);
        showStatus(null);
        setRefreshButtonState(true);
        worker.execute(() -> {
            IpLookup.Result result;
            try {
                result = IpLookup.fetch();
            } catch (IOException | RuntimeException failure) {
                Log.w(TAG, "IP lookup failed (" + failure.getClass().getSimpleName() + ")");
                runOnUiThread(() -> finishLookup(null));
                return;
            }
            runOnUiThread(() -> finishLookup(result));
        });
    }

    private void finishLookup(IpLookup.Result result) {
        if (isDestroyed()) {
            return;
        }

        current = result;
        loading = false;
        lookupFinished = true;
        setRefreshButtonState(false);
        showDetails(result);

        if (result == null) {
            showAddress(R.string.unavailable);
            showStatus(getString(R.string.lookup_error));
            return;
        }

        if (address != null) {
            address.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            address.setTextSize(result.ip.length() > 23 ? 21 : 31);
            address.setText(result.ip);
            elasticPop(address);
        }
        elasticPop(country);
        if (copy != null) {
            copy.setEnabled(true);
            copy.setAlpha(1);
        }

        if (!result.hasLocation()) {
            showStatus(getString(R.string.partial_result));
        } else {
            String updatedAt = DateFormat.getTimeFormat(this).format(new Date());
            showStatus(getString(R.string.updated, updatedAt, result.provider));
        }
    }

    private void showAddress(int label) {
        if (address != null) {
            address.setTypeface(BOLD);
            address.setTextSize(28);
            address.setText(label);
        }
        if (copy != null) {
            copy.setEnabled(false);
            copy.setAlpha(0.54f);
        }
    }

    private void showDetails(IpLookup.Result result) {
        int placePlaceholder = loading ? R.string.place_loading : R.string.place_missing;
        int detailPlaceholder = result == null ? R.string.pending_value : R.string.unknown;
        showValue(country, result == null ? null : result.country, placePlaceholder);
        showValue(region, result == null ? null : result.region, placePlaceholder);
        showValue(city, result == null ? null : result.city, detailPlaceholder);
        showValue(network, result == null ? null : result.network, detailPlaceholder);
    }

    private void showValue(TextView view, String value, int placeholder) {
        if (view == null) {
            return;
        }
        if (value == null || value.isEmpty()) {
            view.setText(placeholder);
        } else {
            view.setText(value);
        }
    }

    private void showStatus(String message) {
        statusMessage = message;
        if (status == null) {
            return;
        }
        status.setText(message);
        status.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    private void copyAddress() {
        if (current == null) {
            return;
        }
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.public_ip), current.ip));
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void setupInsets(View root) {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setNavigationBarColor(Color.TRANSPARENT);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : appearance, appearance);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (!dark) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                window.setNavigationBarColor(background);
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                int left = insets.getSystemWindowInsetLeft();
                int top = insets.getSystemWindowInsetTop();
                int right = insets.getSystemWindowInsetRight();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                    }
                }
                view.setPadding(left, top, right, 0);
            }
            return insets;
        });
    }

    private void addSection(LinearLayout parent, View child, int topMargin) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(MATCH, WRAP);
        layout.topMargin = dp(topMargin);
        parent.addView(child, layout);
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private ImageView icon(int resource) {
        ImageView view = new ImageView(this);
        view.setImageResource(resource);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private TextView text(float size, int color, Typeface face) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(face);
        return view;
    }

    private Button button(int label, int image, int color, int ripple, int radius) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setTypeface(MEDIUM);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(12), dp(6), dp(12), dp(6));
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), rounded(color, radius), null));
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(image, 0, 0, 0);
        button.setCompoundDrawablePadding(dp(7));
        elasticPress(button);
        return button;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class AddressCard extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        AddressCard() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth() - dp(29);
            float y = dp(14);
            paint.setColor(0x286A98F3);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            canvas.drawCircle(x, y, dp(38), paint);
            canvas.drawCircle(x, y, dp(61), paint);
            canvas.drawCircle(x, y, dp(84), paint);
            paint.setColor(0xD3A6F5DC);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x - dp(54), y + dp(28), dp(3), paint);
        }
    }
}
