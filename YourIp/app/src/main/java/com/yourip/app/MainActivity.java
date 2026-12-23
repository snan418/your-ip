package com.yourip.app;

import android.app.Activity;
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
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String TAG = "YourIp";
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private static final String PREFS = "appearance";
    private static final String PREF_THEME_MODE = "theme_mode";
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        themeMode = loadThemeMode();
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
            addressStart = 0xFF101E3C;
            addressEnd = 0xFF1B3262;
            copyBackground = 0xFF314C7B;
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
            refreshButton.setText(R.string.refreshing);
            refreshButton.setContentDescription(getString(R.string.loading));
            refreshButton.setEnabled(false);
            refreshButton.setAlpha(0.72f);
            return;
        }
        refreshButton.setText(R.string.refresh);
        refreshButton.setContentDescription(getString(R.string.refresh_lookup));
        refreshButton.setEnabled(true);
        refreshButton.setAlpha(1);
        if (current != null) {
            showDetails(current);
            address.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            address.setTextSize(current.ip.length() > 23 ? 21 : 31);
            address.setText(current.ip);
            copy.setEnabled(true);
            copy.setAlpha(1);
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
        refresh();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private View createScreen() {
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
        brand.setPadding(dp(22), dp(16), dp(22), dp(8));
        ImageView logo = icon(R.drawable.ic_launcher);
        brand.addView(logo, new LinearLayout.LayoutParams(dp(43), dp(43)));
        TextView title = text(25, ink, BOLD);
        title.setText(R.string.app_name);
        LinearLayout.LayoutParams titleLayout = new LinearLayout.LayoutParams(0, WRAP, 1);
        titleLayout.setMarginStart(dp(12));
        brand.addView(title, titleLayout);
        refreshButton = button(R.string.refresh, 0, blue, 0x33FFFFFF, 14);
        refreshButton.setMinimumWidth(dp(76));
        refreshButton.setContentDescription(getString(R.string.refresh_lookup));
        LinearLayout.LayoutParams refreshLayout = new LinearLayout.LayoutParams(WRAP, WRAP);
        refreshLayout.setMarginStart(dp(8));
        brand.addView(refreshButton, refreshLayout);
        page.addView(brand, new LinearLayout.LayoutParams(MATCH, WRAP));
        page.addView(themeSwitch(), new LinearLayout.LayoutParams(MATCH, WRAP));

        ScrollView scroll = new ScrollView(this);
        page.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        refreshButton.setOnClickListener(view -> {
            scroll.scrollTo(0, 0);
            refresh();
        });

        LinearLayout content = vertical();
        content.setPadding(dp(22), dp(4), dp(22), dp(22));
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));

        addSection(content, locationCard(), 0);
        addSection(content, addressCard(), 14);

        status = text(12, muted, Typeface.DEFAULT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);
        addSection(content, status, 9);

        TextView note = text(12, muted, Typeface.DEFAULT);
        note.setGravity(Gravity.CENTER);
        note.setText(R.string.location_note);
        addSection(content, note, 12);
        return root;
    }

    private View themeSwitch() {
        LinearLayout wrapper = vertical();
        wrapper.setPadding(dp(22), dp(2), dp(22), dp(10));

        LinearLayout segment = horizontal();
        segment.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable segmentBg = rounded(segmentBackground, 14);
        if (dark) {
            segmentBg.setStroke(dp(1), surfaceStroke);
        }
        segment.setBackground(segmentBg);
        segment.setContentDescription(getString(R.string.appearance));

        addThemeOption(segment, ThemeMode.SYSTEM, R.string.theme_system, 0);
        addThemeOption(segment, ThemeMode.LIGHT, R.string.theme_light, 4);
        addThemeOption(segment, ThemeMode.DARK, R.string.theme_dark, 4);
        wrapper.addView(segment, new LinearLayout.LayoutParams(MATCH, WRAP));
        return wrapper;
    }

    private void addThemeOption(LinearLayout segment, ThemeMode mode, int label, int startMargin) {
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
        int fill = selected ? blue : Color.TRANSPARENT;
        option.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F214CC9),
                rounded(fill, 11), rounded(Color.WHITE, 11)));
        option.setOnClickListener(view -> setThemeMode(mode));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, WRAP, 1);
        layout.setMarginStart(dp(startMargin));
        segment.addView(option, layout);
    }

    private View addressCard() {
        LinearLayout card = new AddressCard();
        GradientDrawable addressBackground = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{addressStart, addressEnd});
        addressBackground.setCornerRadius(dp(23));
        card.setBackground(addressBackground);
        card.setClipToOutline(true);
        card.setPadding(dp(21), dp(18), dp(18), dp(21));

        LinearLayout header = horizontal();
        TextView label = text(15, CARD_LABEL, MEDIUM);
        label.setText(R.string.public_ip);
        header.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
        copy = button(R.string.copy, R.drawable.ic_copy, copyBackground, 0x33FFFFFF, 14);
        copy.setTextSize(13);
        copy.setContentDescription(getString(R.string.copy_ip));
        copy.setOnClickListener(view -> copyAddress());
        header.addView(copy, new LinearLayout.LayoutParams(WRAP, WRAP));
        addSection(card, header, 0);

        address = text(30, Color.WHITE, BOLD);
        address.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setGravity(Gravity.START);
        addSection(card, address, 10);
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
        marker.setBackground(rounded(markerBackground, 12));
        marker.setColorFilter(pinTint);
        marker.setPadding(dp(8), dp(8), dp(8), dp(8));
        header.addView(marker, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView label = text(18, ink, BOLD);
        label.setText(R.string.ip_location);
        if (Build.VERSION.SDK_INT >= 28) {
            label.setAccessibilityHeading(true);
        }
        LinearLayout.LayoutParams labelLayout = new LinearLayout.LayoutParams(0, WRAP, 1);
        labelLayout.setMarginStart(dp(10));
        header.addView(label, labelLayout);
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
        loading = true;
        lookupFinished = false;
        statusMessage = null;
        current = null;
        showAddress(R.string.loading);
        showDetails(null);
        showStatus(null);
        refreshButton.setText(R.string.refreshing);
        refreshButton.setContentDescription(getString(R.string.loading));
        refreshButton.setEnabled(false);
        refreshButton.setAlpha(0.72f);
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
        refreshButton.setText(R.string.refresh);
        refreshButton.setContentDescription(getString(R.string.refresh_lookup));
        refreshButton.setEnabled(true);
        refreshButton.setAlpha(1);
        showDetails(result);

        if (result == null) {
            showAddress(R.string.unavailable);
            showStatus(getString(R.string.lookup_error));
            return;
        }

        address.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        address.setTextSize(result.ip.length() > 23 ? 21 : 31);
        address.setText(result.ip);
        copy.setEnabled(true);
        copy.setAlpha(1);

        if (!result.hasLocation()) {
            showStatus(getString(R.string.partial_result));
        } else {
            String updatedAt = DateFormat.getTimeFormat(this).format(new Date());
            showStatus(getString(R.string.updated, updatedAt, result.provider));
        }
    }

    private void showAddress(int label) {
        address.setTypeface(BOLD);
        address.setTextSize(28);
        address.setText(label);
        copy.setEnabled(false);
        copy.setAlpha(0.54f);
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
        if (value == null || value.isEmpty()) {
            view.setText(placeholder);
        } else {
            view.setText(value);
        }
    }

    private void showStatus(String message) {
        statusMessage = message;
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
