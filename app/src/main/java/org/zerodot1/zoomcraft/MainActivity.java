/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Professional 4-tab AMOLED native UI bound to ZoomCraftService. */
public final class MainActivity extends Activity implements ZoomCraftService.UiCallback {
    private static final int TEXT_WHITE = Color.WHITE;
    private static final int ACCENT_GREEN = 0xffbaff00;
    private static final int BORDER_GREEN = 0xff526d20;
    private static final int CAMERA_PERMISSION = 41;
    private static final int MIC_PERMISSION = 42;
    private static final int NETWORK_PERMISSION = 43;
    private static final String LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK";

    private static final int[][] FILTER_SWATCHES = {
        {0xff18181b, 0xffffffff}, // 0: Original
        {0xffffffff, 0xff000000}, // 1: Invert
        {0xff000000, 0xffffff00}, // 2: Yellow on black
        {0xffffff00, 0xff000000}, // 3: Black on yellow
        {0xffffff00, 0xff0000ff}, // 4: Blue on yellow
        {0xff0000ff, 0xffffff00}, // 5: Yellow on blue
        {0xff000000, 0xff00ff00}, // 6: Green on black
        {0xff000000, 0xffff2020}, // 7: Red on black
        {0xffffffff, 0xff000000}, // 8: High contrast
        {0xff2a1400, 0xffffb040}, // 9: Warm amber
        {0xff000000, 0xffd4d4d8}, // 10: Edge enhance
        {0xff27272a, 0xffe4e4e7}, // 11: Grayscale
        {0xff001a10, 0xff34d399}, // 12: Colored edges
        {0xff000000, 0xffffffff},
        {0xff000000, 0xff00ffff},
        {0xff030826, 0xffffc73d},
        {0xff18181b, 0xffffffff},
        {0xff000000, 0xffdedede},
        {0xff000000, 0xffbaff00},
        {0xff003c70, 0xffffb800},
        {0xff003c70, 0xffffb800},
        {0xff67251c, 0xff26ff8c}
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<AudioDeviceInfo> micDevices = new ArrayList<>();
    private final List<LinearLayout> filterCards = new ArrayList<>();
    private final View[] tabPages = new View[4];
    private final Button[] tabButtons = new Button[4];

    private ZoomCraftService service;
    private boolean bound;

    private TextureView preview;
    private ReadingGuideView readingGuide;
    private boolean guideEnabled, guideDim;
    private Button guideAdjust;
    private float guidePosition, guideHeight;
    private int guideColor;
    private TextView status;
    private TextView address;
    private TextView zoomLabel;
    private SeekBar zoomBar;
    private Button serverButton;
    private Button freezeButton;
    private android.widget.CheckBox videoShare, audioShare;
    private Spinner orientationChoice;
    private TextView micState;
    private Button focusButton, saveButton;
    private Button torchButton, mirrorBtn;
    private Spinner cameraSpinner;
    private Spinner micSpinner;
    private ArrayAdapter<String> cameraAdapter;


    private boolean waitingForServerPermission;
    private boolean waitingForCamera;
    private String copiedServerUrls = "";
    private int activeTab = 0;
    private boolean hudVisible = true;
    private float frozenZoom = 1f;
    private float frozenPanX;
    private float frozenPanY;
    private float lastTouchX;
    private float lastTouchY;
    private boolean isDragging;
    private LinearLayout topHud;
    private FrameLayout contentRoot;
    private TextView feedback;
    private final Runnable hideFeedback = () -> {
        if (feedback != null) feedback.setVisibility(View.GONE);
    };
    private LinearLayout bottomHud;
    private LinearLayout primaryActions, secondaryActions;
    private LinearLayout topControls, actionControls, zoomControls;
    private boolean scalePosted;
    private FrameLayout settingsPage;
    private View settingsBackground;
    private int settingsBackgroundAccessibility;
    private int settingsBackgroundFocusability;
    private View settingsPreviousFocus;
    private int lastZoomHapticStep = -1;
    private long lastZoomHapticTime;
    private FrameLayout drawerBackdrop;
    private LinearLayout drawerPanel;
    private ScrollView drawerScroll;
    private float controlScale;
    private final java.util.Map<View, Float> baseSizes = new java.util.WeakHashMap<>();

    private void scaleControls(View view) {
        if (view instanceof TextView text) {
            float base = baseSizes.computeIfAbsent(text, key -> text.getTextSize());
            float size = base * controlScale;
            if (Math.abs(text.getTextSize() - size) > 0.1f)
                text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
            if (text instanceof Button) {
                text.setMinimumHeight(dp(Math.max(48, Math.round(44 * controlScale))));
                boolean action = text.getParent() == primaryActions || text.getParent() == secondaryActions;
                int horizontal = action ? dp(3) : dp(Math.round(9 * controlScale));
                text.setPadding(horizontal, dp(action ? 3 : 5), horizontal, dp(action ? 3 : 5));
            }
        }
        if (view instanceof Spinner spinner) {
            spinner.setMinimumHeight(dp(Math.max(48, Math.round(44 * controlScale))));
        }
        if (view instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) scaleControls(group.getChildAt(i));
    }

    private void scheduleScaleControls(View root) {
        if (scalePosted) return;
        scalePosted = true;
        root.postOnAnimation(() -> {
            scalePosted = false;
            scaleControls(root);
            boolean stacked = controlScale > 1.3f;
            if (drawerScroll != null && root.getWidth() > 0) {
                int width = Math.min(Math.round(dp(260) * Math.max(1f, controlScale / 0.8f)),
                        Math.max(dp(180), root.getWidth() - dp(24)));
                ViewGroup.LayoutParams params = drawerScroll.getLayoutParams();
                if (params != null && params.width != width) {
                    params.width = width;
                    drawerScroll.setLayoutParams(params);
                }
            }
            if (topHud != null && topControls != null) {
                topHud.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                cameraSpinner.setLayoutParams(stacked
                        ? new LinearLayout.LayoutParams(-1, -2)
                        : new LinearLayout.LayoutParams(0, -2, 1));
            }
            if (zoomControls != null) {
                zoomControls.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                zoomBar.setLayoutParams(stacked
                        ? new LinearLayout.LayoutParams(-1, dp(48))
                        : new LinearLayout.LayoutParams(0, dp(48), 1));
            }
            if (primaryActions != null && secondaryActions != null && torchButton != null && saveButton != null) {
                boolean compact = root.getWidth() >= dp(350) && controlScale <= 1.05f;
                LinearLayout destination = compact ? primaryActions : secondaryActions;
                if (torchButton.getParent() != destination) {
                    ((ViewGroup) torchButton.getParent()).removeView(torchButton);
                    ((ViewGroup) saveButton.getParent()).removeView(saveButton);
                    destination.addView(torchButton);
                    destination.addView(saveButton);
                }
                secondaryActions.setVisibility(compact ? View.GONE : View.VISIBLE);
            }
            if (actionControls != null) {
                for (int i = 0; i < actionControls.getChildCount(); i++) {
                    if (!(actionControls.getChildAt(i) instanceof LinearLayout row)) continue;
                    row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                    for (int j = 0; j < row.getChildCount(); j++) {
                        LinearLayout.LayoutParams params = stacked
                                ? new LinearLayout.LayoutParams(-1, -2)
                                : new LinearLayout.LayoutParams(0, -2, 1);
                        params.setMargins(dp(2), dp(1), dp(2), dp(1));
                        row.getChildAt(j).setLayoutParams(params);
                    }
                }
            }
        });
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((ZoomCraftService.LocalBinder) binder).getService();
            bound = true;
            service.setUiCallback(MainActivity.this);
            syncUiFromService();
            orientationChoice.setSelection(service.layoutMode());
            restoreInput();
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                service.startCameraIfPermitted();
            }
            if (preview != null && preview.isAvailable()) {
                service.attachPreview(preview.getSurfaceTexture(), preview.getWidth(), preview.getHeight());
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bound = false;
            service = null;
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        controlScale = getPreferences(MODE_PRIVATE).getFloat("controls", 0.8f);
        var local = getPreferences(MODE_PRIVATE);
        guideEnabled = local.getBoolean("guide_enabled", false);
        guideDim = local.getBoolean("guide_dim", true);
        guidePosition = local.getFloat("guide_position", .5f);
        guideHeight = local.getFloat("guide_height", .16f);
        guideColor = local.getInt("guide_color", Color.WHITE);
        FrameLayout root = createUi();
        scheduleScaleControls(root);
        root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) scheduleScaleControls(root);
        });
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            if (topHud != null) topHud.setPadding(dp(12), dp(6) + bars.top, dp(12), dp(6));
            if (bottomHud != null) bottomHud.setPadding(dp(6), dp(2), dp(6), dp(2) + bars.bottom);
            if (drawerPanel != null) drawerPanel.setPadding(dp(16), dp(16) + bars.top, dp(16), dp(16) + bars.bottom);
            for (int i = 1; i < 4; i++) {
                if (tabPages[i] != null) tabPages[i].setPadding(0, bars.top, 0, bars.bottom);
            }
            return insets;
        });
        setContentView(root);

        WindowInsetsController insetsController = getWindow().getInsetsController();
        if (insetsController != null) {
            insetsController.setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }

        setMicrophones();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasCategory(Intent.CATEGORY_ACCESSIBILITY_SHORTCUT_TARGET)) {
            closeSettingsPage();
            closeDrawer();
            selectTab(0);
            hudVisible = true;
            topHud.setVisibility(View.VISIBLE);
            bottomHud.setVisibility(View.VISIBLE);
        }
    }

    private FrameLayout createUi() {
        FrameLayout root = new FrameLayout(this);
        contentRoot = root;
        root.setBackgroundColor(Color.BLACK);

        tabPages[0] = buildMagnifierTab();
        tabPages[1] = buildFiltersTab();
        tabPages[2] = buildServerTab();
        tabPages[3] = buildInfoTab();
        for (View page : tabPages) {
            root.addView(page, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Hamburger Slide-Over Drawer
        drawerBackdrop = new FrameLayout(this);
        drawerBackdrop.setBackgroundColor(0xAA000000);
        drawerBackdrop.setVisibility(View.GONE);
        drawerBackdrop.setOnClickListener(v -> closeDrawer());

        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(Color.BLACK);
        drawerPanel.setPadding(dp(16), dp(20), dp(16), dp(20));
        drawerBackdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        drawerPanel.setAccessibilityPaneTitle("ZoomCraft");

        TextView drawerTitle = text("ZoomCraft", 20);
        drawerTitle.setTextColor(TEXT_WHITE);
        drawerTitle.setTypeface(null, Typeface.BOLD);
        drawerTitle.setPadding(dp(4), 0, 0, dp(16));
        drawerPanel.addView(drawerTitle);

        int[] tabStrings = {R.string.tab_magnifier, R.string.tab_filters, R.string.tab_server, R.string.tab_info};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button b = outlinedButton(getString(tabStrings[i]));
            b.setOnClickListener(v -> {
                selectTab(idx);
                closeDrawer();
            });
            tabButtons[i] = b;
            addDrawerButton(b);
        }

        Button appSettings = outlinedButton(getString(R.string.app_settings));
        appSettings.setOnClickListener(v -> { closeDrawer(); showSettingsPage(false); });
        addDrawerButton(appSettings);
        Button tools = outlinedButton(getString(R.string.reading_tools));
        tools.setOnClickListener(v -> { closeDrawer(); showSettingsPage(true); });
        addDrawerButton(tools);
        Button settings = outlinedButton(getString(R.string.shortcut_button));
        settings.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (android.content.ActivityNotFoundException e) {
                showMessage(R.string.shortcut_description, true);
            }
        });
        addDrawerButton(settings);
        Button close = outlinedButton(getString(R.string.close_menu));
        close.setOnClickListener(v -> closeDrawer());
        addDrawerButton(close);
        drawerScroll = new ScrollView(this);
        drawerScroll.setFillViewport(true);
        drawerScroll.addView(drawerPanel);
        drawerBackdrop.addView(drawerScroll, new FrameLayout.LayoutParams(
                dp(260), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        root.addView(drawerBackdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        selectTab(0);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                    if (settingsPage != null) closeSettingsPage();
                    else if (drawerBackdrop.getVisibility() == View.VISIBLE) closeDrawer();
                    else if (activeTab != 0) selectTab(0);
                    else if (!hudVisible) toggleHud();
                    else finish();
                });
        return root;
    }

    private Button outlinedButton(String title) {
        Button button = pillButton(title);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setMinWidth(0);
        button.setMinimumHeight(dp(48));
        button.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 12));
        return button;
    }

    private void addDrawerButton(Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        drawerPanel.addView(button, params);
    }

    private static int[] filterLabels() {
        int[] labels = {R.string.filter_0, R.string.filter_1, R.string.filter_2, R.string.filter_3, R.string.filter_4, R.string.filter_5, R.string.filter_6, R.string.filter_7, R.string.filter_8, R.string.filter_9, R.string.filter_10, R.string.filter_11, R.string.filter_12, R.string.filter_13, R.string.filter_14, R.string.filter_15, R.string.filter_16, R.string.filter_17, R.string.filter_18, R.string.filter_19, R.string.filter_20, R.string.filter_21};
        return labels;
    }

    private void closeSettingsPage() {
        if (settingsPage == null) return;
        ViewGroup parent = (ViewGroup) settingsPage.getParent();
        if (parent != null) parent.removeView(settingsPage);
        if (settingsBackground != null) {
            settingsBackground.setImportantForAccessibility(settingsBackgroundAccessibility);
            if (settingsBackground instanceof ViewGroup group)
                group.setDescendantFocusability(settingsBackgroundFocusability);
            settingsBackground = null;
        }
        settingsPage = null;
        if (settingsPreviousFocus != null && settingsPreviousFocus.isAttachedToWindow())
            settingsPreviousFocus.requestFocus();
        settingsPreviousFocus = null;
        if (service != null) syncUiFromService();
    }

    private void showSettingsPage(boolean readingOnly) {
        closeSettingsPage();
        settingsPage = new FrameLayout(this);
        settingsPage.setBackgroundColor(Color.BLACK);
        settingsPage.setClickable(true);
        settingsPage.setFocusableInTouchMode(true);
        settingsPage.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        settingsPage.setAccessibilityPaneTitle(getString(readingOnly ? R.string.reading_tools : R.string.app_settings));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(16));
        Button back = pillButton(getString(R.string.back_to_magnifier));
        back.setOnClickListener(v -> closeSettingsPage());
        page.addView(back);
        TextView heading = text(getString(readingOnly ? R.string.reading_tools : R.string.app_settings), 24);
        heading.setAccessibilityHeading(true);
        heading.setTextColor(TEXT_WHITE);
        page.addView(heading);
        if (!readingOnly) {
            TextView cameraHeading = text(getString(R.string.tab_magnifier), 20);
            cameraHeading.setAccessibilityHeading(true);
            page.addView(cameraHeading);
            if (service != null) {
                Spinner cameras = new Spinner(this);
                cameras.setContentDescription(getString(R.string.camera_select));
                String[] ids = service.getCameraIds();
                List<String> names = new ArrayList<>();
                for (String id : ids) names.add(getString(id.contains("#") ? R.string.multi_camera_id : R.string.camera_id, id));
                cameras.setAdapter(adapter(names));
                int selected = Arrays.asList(ids).indexOf(service.getSelectedCamera());
                if (selected >= 0) cameras.setSelection(selected);
                cameras.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override public void onNothingSelected(AdapterView<?> parent) {}
                    @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                        if (service != null && pos >= 0 && pos < ids.length && !service.isFrozen()) service.selectCamera(ids[pos]);
                    }
                });
                page.addView(cameras);
                TextView zoomTitle = text(getString(R.string.zoom), 17);
                page.addView(zoomTitle);
                SeekBar zoom = new SeekBar(this);
                zoom.setContentDescription(getString(R.string.zoom));
                zoom.setMax(150);
                zoom.setProgress(Math.round((service.getZoom() - 1) * 10));
                zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onStartTrackingTouch(SeekBar bar) {}
                    @Override public void onStopTrackingTouch(SeekBar bar) {}
                    @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                        if (!user || service == null || service.isFrozen()) return;
                        float value = 1 + progress / 10f;
                        service.setZoom(value);
                        bar.setStateDescription(getString(R.string.zoom_value, value));
                        zoomHaptic(bar, value);
                    }
                });
                page.addView(zoom);
                Spinner filters = new Spinner(this);
                filters.setContentDescription(getString(R.string.filter_label));
                List<String> namesOfFilters = new ArrayList<>();
                for (int label : filterLabels()) namesOfFilters.add(getString(label));
                filters.setAdapter(adapter(namesOfFilters));
                filters.setSelection(service.getFilter().ordinal());
                filters.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override public void onNothingSelected(AdapterView<?> parent) {}
                    @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                        if (service != null && !service.isFrozen() && pos >= 0 && pos < MagnifierEngine.Filter.values().length)
                            service.setFilter(MagnifierEngine.Filter.values()[pos]);
                    }
                });
                page.addView(filters);
                android.widget.CheckBox mirror = new android.widget.CheckBox(this);
                mirror.setText(R.string.mirror);
                mirror.setTextColor(TEXT_WHITE);
                mirror.setChecked(service.isMirrored());
                mirror.setOnCheckedChangeListener((button, checked) -> {
                    if (service != null && service.isMirrored() != checked) service.toggleMirrorX();
                });
                page.addView(mirror);
                Button rotate = pillButton(getString(R.string.rotate_clockwise));
                rotate.setOnClickListener(v -> { if (service != null) service.cycleRotationOffset(); });
                page.addView(rotate);
                android.widget.CheckBox torch = new android.widget.CheckBox(this);
                torch.setText(R.string.torch_label);
                torch.setTextColor(TEXT_WHITE);
                torch.setChecked(service.isTorch());
                torch.setOnCheckedChangeListener((button, checked) -> { if (service != null) service.setTorch(checked); });
                page.addView(torch);
                TextView networkHeading = text(getString(R.string.tab_server), 20);
                networkHeading.setAccessibilityHeading(true);
                page.addView(networkHeading);
                Spinner layout = new Spinner(this);
                layout.setContentDescription(getString(R.string.layout));
                layout.setAdapter(adapter(Arrays.asList(getString(R.string.auto_mode), getString(R.string.portrait), getString(R.string.landscape))));
                layout.setSelection(service.layoutMode());
                layout.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override public void onNothingSelected(AdapterView<?> parent) {}
                    @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                        if (service != null && service.layoutMode() != pos) service.setLayoutMode(pos);
                    }
                });
                page.addView(layout);
            }
            TextView sizeLabel = text(getString(R.string.control_size), 17);
            page.addView(sizeLabel);
            SeekBar scale = new SeekBar(this);
            scale.setContentDescription(sizeLabel.getText());
            scale.setMax(1200);
            scale.setProgress(Math.round((controlScale - 0.8f) * 1000));
            scale.setStateDescription(Math.round(controlScale * 125) + "%");
            scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                    if (!user) return;
                    controlScale = 0.8f + progress / 1000f;
                    bar.setStateDescription(Math.round(controlScale * 125) + "%");
                    View root = findViewById(android.R.id.content);
                    scheduleScaleControls(root);
                    getPreferences(MODE_PRIVATE).edit().putFloat("controls", controlScale).apply();
                }
            });
            page.addView(scale, new LinearLayout.LayoutParams(-1, dp(52)));
            android.widget.CheckBox zoomHaptics = new android.widget.CheckBox(this);
            zoomHaptics.setText(R.string.zoom_haptics);
            zoomHaptics.setTextColor(TEXT_WHITE);
            zoomHaptics.setChecked(getPreferences(MODE_PRIVATE).getBoolean("zoom_haptics", true));
            zoomHaptics.setOnCheckedChangeListener((button, checked) ->
                    getPreferences(MODE_PRIVATE).edit().putBoolean("zoom_haptics", checked).apply());
            page.addView(zoomHaptics);
            for (int index : new int[]{1, 2}) {
                Button link = pillButton(getString(index == 1 ? R.string.tab_filters : R.string.tab_server));
                link.setOnClickListener(v -> { closeSettingsPage(); selectTab(index); });
                page.addView(link);
            }
            Button accessibility = pillButton(getString(R.string.shortcut_button));
            accessibility.setOnClickListener(v -> {
                try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (android.content.ActivityNotFoundException e) {
                    showMessage(R.string.shortcut_description, true);
                }
            });
            page.addView(accessibility);
            TextView reading = text(getString(R.string.reading_tools), 20);
            reading.setAccessibilityHeading(true);
            page.addView(reading);
        }
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(12), dp(18), dp(12));
        android.widget.CheckBox toggle = new android.widget.CheckBox(this);
        toggle.setText(R.string.reading_guide);
        toggle.setTextColor(TEXT_WHITE);
        toggle.setChecked(guideEnabled);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            guideEnabled = checked;
            updateReadingGuide();
        });
        panel.addView(toggle);
        addGuideSlider(panel, R.string.guide_position, guidePosition, value -> guidePosition = value);
        addGuideSlider(panel, R.string.guide_height, guideHeight, value -> guideHeight = value);
        android.widget.CheckBox dim = new android.widget.CheckBox(this);
        dim.setText(R.string.guide_dim);
        dim.setTextColor(TEXT_WHITE);
        dim.setChecked(guideDim);
        dim.setOnCheckedChangeListener((button, checked) -> {
            guideDim = checked;
            updateReadingGuide();
        });
        panel.addView(dim);
        Spinner colors = new Spinner(this);
        colors.setContentDescription(getString(R.string.guide_color));
        colors.setAdapter(adapter(Arrays.asList(getString(R.string.guide_white),
                getString(R.string.guide_lime), getString(R.string.guide_yellow))));
        int[] colorValues = {Color.WHITE, 0xffbaff00, 0xffffff00};
        colors.setSelection(guideColor == colorValues[1] ? 1 : guideColor == colorValues[2] ? 2 : 0);
        colors.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) { }
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                if (index >= 0 && index < colorValues.length && guideColor != colorValues[index]) {
                    guideColor = colorValues[index];
                    updateReadingGuide();
                }
            }
        });
        panel.addView(colors);
        android.widget.CheckBox contrast = new android.widget.CheckBox(this);
        contrast.setText(R.string.auto_contrast);
        contrast.setTextColor(TEXT_WHITE);
        contrast.setChecked(service != null && service.autoContrast());
        contrast.setOnCheckedChangeListener((button, checked) -> {
            if (service != null) service.setAutoContrast(checked);
        });
        panel.addView(contrast);
        android.widget.CheckBox lighting = new android.widget.CheckBox(this);
        lighting.setText(R.string.lighting_warnings);
        lighting.setTextColor(TEXT_WHITE);
        lighting.setChecked(service != null && service.lightingWarnings());
        lighting.setOnCheckedChangeListener((button, checked) -> {
            if (service != null) service.setLightingWarnings(checked);
        });
        panel.addView(lighting);
        android.widget.CheckBox haptics = new android.widget.CheckBox(this);
        haptics.setText(R.string.focus_haptics);
        haptics.setTextColor(TEXT_WHITE);
        haptics.setChecked(getPreferences(MODE_PRIVATE).getBoolean("focus_haptics", true));
        haptics.setOnCheckedChangeListener((button, checked) ->
                getPreferences(MODE_PRIVATE).edit().putBoolean("focus_haptics", checked).apply());
        panel.addView(haptics);
        android.widget.CheckBox remember = new android.widget.CheckBox(this);
        remember.setText(R.string.remember_position);
        remember.setTextColor(TEXT_WHITE);
        remember.setChecked(getPreferences(MODE_PRIVATE).getBoolean("remember_position", false));
        remember.setOnCheckedChangeListener((button, checked) ->
                getPreferences(MODE_PRIVATE).edit().putBoolean("remember_position", checked).apply());
        panel.addView(remember);
        TextView noiseTitle = text(getString(R.string.noise_reduction), 16);
        panel.addView(noiseTitle);
        Spinner noise = new Spinner(this);
        noise.setContentDescription(getString(R.string.noise_reduction));
        noise.setAdapter(adapter(java.util.Arrays.asList(getString(R.string.noise_auto),
                getString(R.string.noise_off), getString(R.string.noise_quality))));
        noise.setSelection(service == null ? ImageTuning.AUTO : service.noisePreference());
        noise.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                if (service != null && service.noisePreference() != position) service.setNoisePreference(position);
            }
        });
        panel.addView(noise);
        android.widget.CheckBox adaptive = new android.widget.CheckBox(this);
        adaptive.setText(R.string.automatic_sharpness);
        adaptive.setTextColor(TEXT_WHITE);
        adaptive.setChecked(service == null || service.automaticSharpness());
        adaptive.setOnCheckedChangeListener((button, checked) -> {
            if (service != null) service.setAutomaticSharpness(checked);
        });
        panel.addView(adaptive);
        TextView sharpnessTitle = text(getString(R.string.sharpness), 16);
        panel.addView(sharpnessTitle);
        SeekBar sharpnessSlider = new SeekBar(this);
        sharpnessSlider.setContentDescription(getString(R.string.sharpness));
        sharpnessSlider.setMax(30);
        sharpnessSlider.setProgress(Math.round((service == null ? 1.5f : service.sharpness()) * 10));
        sharpnessSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (user && service != null) service.setSharpness(progress / 10f);
            }
        });
        panel.addView(sharpnessSlider);
        Spinner profiles = new Spinner(this);
        profiles.setContentDescription(getString(R.string.reading_profile));
        profiles.setAdapter(adapter(java.util.Arrays.asList(getString(R.string.profile_book),
                getString(R.string.profile_invoice), getString(R.string.profile_label))));
        panel.addView(profiles);
        Button load = pillButton(getString(R.string.load_selected_profile));
        Button save = pillButton(getString(R.string.save_selected_profile));
        panel.addView(load);
        panel.addView(save);
        page.addView(panel);
        load.setOnClickListener(v -> {
            int index = profiles.getSelectedItemPosition();
            if (service != null && !service.isFrozen() && index >= 0) {
                service.loadProfile(ReadingProfiles.IDS[index]);
                syncUiFromService();
                closeSettingsPage();
                closeDrawer();
            }
        });
        save.setOnClickListener(v -> {
            int index = profiles.getSelectedItemPosition();
            if (service != null && index >= 0) {
                service.saveProfile(ReadingProfiles.IDS[index]);
                showMessage(R.string.profile_saved, false);
            }
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        settingsPage.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        ViewGroup content = findViewById(android.R.id.content);
        if (content.getChildCount() > 0) {
            settingsBackground = content.getChildAt(0);
            settingsPreviousFocus = settingsBackground.findFocus();
            if (settingsBackground instanceof ViewGroup group) {
                settingsBackgroundFocusability = group.getDescendantFocusability();
                group.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            settingsBackgroundAccessibility = settingsBackground.getImportantForAccessibility();
            settingsBackground.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        content.addView(settingsPage, new ViewGroup.LayoutParams(-1, -1));
        settingsPage.requestApplyInsets();
        scheduleScaleControls(content);
        settingsPage.requestFocus();
    }

    private void zoomHaptic(View target, float zoom) {
        if (!getPreferences(MODE_PRIVATE).getBoolean("zoom_haptics", true)) return;
        int step = (int) Math.floor((zoom - 1f) * 2f + 0.001f);
        if (step == lastZoomHapticStep) return;
        lastZoomHapticStep = step;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastZoomHapticTime >= 80) {
            lastZoomHapticTime = now;
            target.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    private void updateReadingGuide() {
        if (readingGuide != null) readingGuide.update(guideEnabled, guidePosition, guideHeight, guideColor, guideDim);
        if (guideAdjust != null) guideAdjust.setVisibility(guideEnabled ? View.VISIBLE : View.GONE);
        getPreferences(MODE_PRIVATE).edit().putBoolean("guide_enabled", guideEnabled)
                .putBoolean("guide_dim", guideDim)
                .putFloat("guide_position", guidePosition).putFloat("guide_height", guideHeight)
                .putInt("guide_color", guideColor).apply();
    }

    private void addGuideSlider(LinearLayout panel, int label, float value, java.util.function.Consumer<Float> change) {
        TextView title = text(getString(label), 16);
        panel.addView(title);
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(getString(label));
        slider.setMax(100);
        if (label == R.string.guide_height) slider.setMin(4);
        slider.setProgress(Math.round(value * 100));
        slider.setStateDescription(slider.getProgress() + "%");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                bar.setStateDescription(progress + "%");
                if (user) {
                    change.accept(progress / 100f);
                    updateReadingGuide();
                }
            }
        });
        LinearLayout steps = row();
        Button less = pillButton("−");
        Button more = pillButton("+");
        less.setContentDescription(getString(R.string.guide_decrease, getString(label)));
        more.setContentDescription(getString(R.string.guide_increase, getString(label)));
        steps.addView(less, new LinearLayout.LayoutParams(dp(48), dp(48)));
        steps.addView(slider, new LinearLayout.LayoutParams(0, dp(48), 1));
        steps.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
        for (Button button : new Button[]{less, more}) {
            button.setOnClickListener(v -> {
                int next = Math.max(slider.getMin(), Math.min(slider.getMax(),
                        slider.getProgress() + (v == less ? -5 : 5)));
                slider.setProgress(next);
                change.accept(next / 100f);
                updateReadingGuide();
            });
        }
        panel.addView(steps);
    }

    private void openDrawer() {
        for (View page : tabPages) {
            page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if (page instanceof ViewGroup group) group.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        drawerBackdrop.setVisibility(View.VISIBLE);
        tabButtons[0].requestFocus();
    }

    private void closeDrawer() {
        drawerBackdrop.setVisibility(View.GONE);
        for (View page : tabPages) {
            page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            if (page instanceof ViewGroup group) group.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
    }

    private Button hamburgerButton() {
        Button b = pillButton("☰");
        b.setContentDescription(getString(R.string.menu));
        b.setTextSize(20);
        b.setMinWidth(0);
        b.setMinimumWidth(dp(48));
        b.setMinHeight(0);
        b.setMinimumHeight(dp(48));
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
        b.setOnClickListener(v -> openDrawer());
        return b;
    }

    // The preview implements performClick; focus and pan also have accessible controls.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private View buildMagnifierTab() {
        FrameLayout tab = new FrameLayout(this);
        tab.setBackgroundColor(Color.BLACK);

        preview = new TextureView(this) {
            @Override public boolean performClick() {
                super.performClick();
                if (service != null && service.isFrozen()) toggleHud();
                return true;
            }
        };
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                if (service != null) service.attachPreview(surface, width, height);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                if (service != null) service.attachPreview(surface, width, height);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                if (service != null) service.detachPreview();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {
            }
        });
        ScaleGestureDetector scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (service == null) return false;
                if (service.isFrozen()) {
                    frozenZoom = Math.max(1f, Math.min(10f, frozenZoom * detector.getScaleFactor()));
                    float limit = frozenZoom - 1f;
                    frozenPanX = Math.max(-limit, Math.min(limit, frozenPanX));
                    frozenPanY = Math.max(-limit, Math.min(limit, frozenPanY));
                    zoomBar.setProgress(Math.round((frozenZoom - 1f) * 10));
                    service.setFrozenTransform(frozenZoom, frozenPanX, frozenPanY);
                    zoomHaptic(preview, frozenZoom);
                } else {
                    float nextZoom = Math.max(1f, Math.min(16f, service.getZoom() * detector.getScaleFactor()));
                    service.setZoom(nextZoom);
                    zoomHaptic(preview, nextZoom);
                    zoomBar.setProgress(Math.round((nextZoom - 1f) * 10f));
                    zoomLabel.setText(getString(R.string.zoom_value, nextZoom));
                }
                return true;
            }
        });

        preview.setOnTouchListener((v, event) -> {
            scaleDetector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    isDragging = false;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    isDragging = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (event.getPointerCount() == 1 && !scaleDetector.isInProgress()) {
                        float dx = event.getX() - lastTouchX;
                        float dy = event.getY() - lastTouchY;
                        if (Math.hypot(dx, dy) > dp(6)) isDragging = true;
                        if (isDragging && service != null && service.isFrozen() && frozenZoom > 1f) {
                            float limit = frozenZoom - 1f;
                            frozenPanX = Math.max(-limit, Math.min(limit, frozenPanX + (dx / Math.max(1, v.getWidth())) * 2f));
                            frozenPanY = Math.max(-limit, Math.min(limit, frozenPanY - (dy / Math.max(1, v.getHeight())) * 2f));
                            service.setFrozenTransform(frozenZoom, frozenPanX, frozenPanY);
                        }
                        lastTouchX = event.getX();
                        lastTouchY = event.getY();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (!isDragging && !scaleDetector.isInProgress()) {
                        if (service != null && !service.isFrozen()) {
                            service.triggerFocus(
                                    event.getX() / Math.max(1, v.getWidth()),
                                    event.getY() / Math.max(1, v.getHeight()));
                        } else {
                            v.performClick();
                        }
                    }
                    break;
            }
            return true;
        });
        tab.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        readingGuide = new ReadingGuideView(this);
        updateReadingGuide();
        tab.addView(readingGuide, new FrameLayout.LayoutParams(-1, -1));

        // Camera controls.
        topHud = new LinearLayout(this);
        topHud.setOrientation(LinearLayout.HORIZONTAL);
        topHud.setGravity(Gravity.CENTER_VERTICAL);
        topHud.setBackgroundColor(Color.BLACK);
        topHud.setPadding(dp(12), dp(6), dp(12), dp(6));
        topControls = row();
        topControls.setGravity(Gravity.CENTER_VERTICAL);
        topHud.addView(topControls);

        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.rightMargin = dp(10);
        topControls.addView(hamburgerButton(), hLp);

        status = text(getString(R.string.status_loading), 11);
        status.setVisibility(View.GONE);
        status.setTextColor(TEXT_WHITE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setMaxLines(2);

        Button rotateBtn = pillButton("↻");
        rotateBtn.setContentDescription(getString(R.string.rotate_clockwise));
        rotateBtn.setTextSize(15);
        rotateBtn.setMinWidth(0);
        rotateBtn.setMinimumWidth(dp(48));
        rotateBtn.setMinHeight(0);
        rotateBtn.setMinimumHeight(dp(48));
        rotateBtn.setPadding(dp(8), dp(2), dp(8), dp(2));
        rotateBtn.setOnClickListener(v -> {
            if (service != null) service.cycleRotationOffset();
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.rightMargin = dp(6);
        topControls.addView(rotateBtn, rLp);

        mirrorBtn = pillButton("⇄");
        mirrorBtn.setContentDescription(getString(R.string.mirror));
        mirrorBtn.setTextSize(20);
        mirrorBtn.setMinWidth(0);
        mirrorBtn.setMinimumWidth(dp(48));
        mirrorBtn.setMinHeight(0);
        mirrorBtn.setMinimumHeight(dp(48));
        mirrorBtn.setPadding(dp(8), dp(2), dp(8), dp(2));
        mirrorBtn.setOnClickListener(v -> {
            if (service != null) {
                service.toggleMirrorX();
                mirrorBtn.setSelected(service.isMirrored());
            }
        });
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.rightMargin = dp(8);
        topControls.addView(mirrorBtn, mLp);

        cameraSpinner = new Spinner(this);
        cameraSpinner.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 10));
        cameraAdapter = adapter(new ArrayList<>());
        cameraSpinner.setAdapter(cameraAdapter);
        cameraSpinner.setContentDescription(getString(R.string.camera_label));
        cameraSpinner.setMinimumHeight(dp(48));
        topHud.addView(cameraSpinner, weight());
        cameraSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> p) {}
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (service != null) {
                    String[] ids = service.getCameraIds();
                    if (pos >= 0 && pos < ids.length) service.selectCamera(ids[pos]);
                }
            }
        });
        tab.addView(topHud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Keep the primary action visible without horizontal scrolling.
        bottomHud = row();
        bottomHud.setOrientation(LinearLayout.VERTICAL);
        LinearLayout zoomRow = row();
        zoomControls = zoomRow;
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        bottomHud.addView(zoomRow);
        guideAdjust = pillButton(getString(R.string.guide_adjust));
        guideAdjust.setVisibility(guideEnabled ? View.VISIBLE : View.GONE);
        guideAdjust.setOnClickListener(v -> showSettingsPage(true));
        bottomHud.addView(guideAdjust);
        LinearLayout actions = row();
        actions.setOrientation(LinearLayout.VERTICAL);
        actionControls = actions;
        primaryActions = row();
        secondaryActions = row();
        actions.addView(primaryActions);
        actions.addView(secondaryActions);
        bottomHud.addView(actions);
        bottomHud.setGravity(Gravity.CENTER_VERTICAL);
        bottomHud.setBackgroundColor(Color.BLACK);
        bottomHud.setPadding(dp(6), dp(2), dp(6), dp(2));

        zoomLabel = text(getString(R.string.zoom_value, 1f), 11);
        zoomRow.addView(zoomLabel);
        zoomBar = new SeekBar(this);
        zoomBar.setMinimumHeight(dp(48));
        zoomBar.setContentDescription(getString(R.string.zoom));
        zoomBar.setMax(150);
        zoomBar.setProgress(0);
        zoomBar.setThumbTintList(ColorStateList.valueOf(ACCENT_GREEN));
        zoomBar.setProgressTintList(ColorStateList.valueOf(TEXT_WHITE));
        zoomRow.addView(zoomBar, new LinearLayout.LayoutParams(0, dp(48), 1));
        zoomBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                float z = 1f + p / 10f;
                zoomLabel.setText(getString(R.string.zoom_value, z));
                s.setStateDescription(zoomLabel.getText());
                if (user && service != null) {
                    zoomHaptic(s, z);
                    if (service.isFrozen()) {
                        frozenZoom = Math.min(10, z);
                        float limit = frozenZoom - 1;
                        frozenPanX = Math.max(-limit, Math.min(limit, frozenPanX));
                        frozenPanY = Math.max(-limit, Math.min(limit, frozenPanY));
                        service.setFrozenTransform(frozenZoom, frozenPanX, frozenPanY);
                    } else service.setZoom(z);
                }
            }
        });

        freezeButton = pillButton(getString(R.string.freeze));
        freezeButton.setTextSize(16);
        freezeButton.setPadding(dp(10), dp(4), dp(10), dp(4));
        freezeButton.setMinHeight(0);
        freezeButton.setMinimumHeight(dp(48));
        freezeButton.setOnClickListener(v -> {
            if (service != null) {
                boolean next = !service.isFrozen();
                if (!next) {
                    if (getPreferences(MODE_PRIVATE).getBoolean("remember_position", false)) {
                        getPreferences(MODE_PRIVATE).edit().putFloat("still_zoom", frozenZoom)
                                .putFloat("still_x", frozenPanX).putFloat("still_y", frozenPanY).apply();
                    }
                    frozenZoom = 1f;
                    frozenPanX = 0f;
                    frozenPanY = 0f;
                } else if (getPreferences(MODE_PRIVATE).getBoolean("remember_position", false)) {
                    var local = getPreferences(MODE_PRIVATE);
                    frozenZoom = Math.max(1, Math.min(10, local.getFloat("still_zoom", 1)));
                    float limit = frozenZoom - 1;
                    frozenPanX = Math.max(-limit, Math.min(limit, local.getFloat("still_x", 0)));
                    frozenPanY = Math.max(-limit, Math.min(limit, local.getFloat("still_y", 0)));
                }
                service.setFrozen(next);
                if (next) service.setFrozenTransform(frozenZoom, frozenPanX, frozenPanY);
                if (getPreferences(MODE_PRIVATE).getBoolean("focus_haptics", true))
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
                freezeButton.setText(next ? getString(R.string.live) : getString(R.string.freeze));
                syncFreeze();
            }
        });
        primaryActions.addView(freezeButton, weight());
        focusButton = pillButton(getString(R.string.focus_short));
        focusButton.setContentDescription(getString(R.string.focus));
        focusButton.setOnClickListener(v -> {
            if (service != null) service.triggerFocus(0.5f, 0.5f);
        });
        primaryActions.addView(focusButton, weight());

        saveButton = pillButton(getString(R.string.save_short));
        saveButton.setContentDescription(getString(R.string.save_still));
        saveButton.setOnClickListener(v -> {
            if (service == null) return;
            // Saving from live view first freezes the current frame.
            if (!service.isFrozen()) freezeButton.performClick();
            if (!service.isFrozen()) return;
            saveButton.setEnabled(false);
            service.saveStill(ok -> {
                if (isDestroyed()) return;
                saveButton.setEnabled(true);
                int message = ok ? R.string.saved_still : R.string.failed_still;
                showMessage(message, false);
            });
        });
        secondaryActions.addView(saveButton, weight());
        int[] directions = {R.string.pan_left, R.string.pan_right, R.string.pan_up, R.string.pan_down};
        zoomBar.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view,
                    android.view.accessibility.AccessibilityNodeInfo node) {
                super.onInitializeAccessibilityNodeInfo(view, node);
                if (service != null && service.isFrozen() && frozenZoom > 1f)
                    for (int id : directions)
                        node.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(id, getString(id)));
            }

            @Override public boolean performAccessibilityAction(View view, int action, Bundle args) {
                if (service != null && service.isFrozen() && frozenZoom > 1f)
                    for (int id : directions) if (action == id) return panStill(id);
                return super.performAccessibilityAction(view, action, args);
            }
        });
        preview.setOnKeyListener((v, key, event) -> {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN || frozenZoom <= 1f) return false;
            return switch (key) {
                case android.view.KeyEvent.KEYCODE_DPAD_LEFT -> panStill(R.string.pan_left);
                case android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> panStill(R.string.pan_right);
                case android.view.KeyEvent.KEYCODE_DPAD_UP -> panStill(R.string.pan_up);
                case android.view.KeyEvent.KEYCODE_DPAD_DOWN -> panStill(R.string.pan_down);
                default -> false;
            };
        });

        torchButton = pillButton(getString(R.string.torch_off));
        torchButton.setTextSize(16);
        torchButton.setPadding(dp(10), dp(4), dp(10), dp(4));
        torchButton.setMinHeight(0);
        torchButton.setMinimumHeight(dp(48));
        torchButton.setOnClickListener(v -> {
            if (service != null) {
                boolean next = !service.isTorch();
                service.setTorch(next);
                torchButton.setText(next ? getString(R.string.torch_on) : getString(R.string.torch_off));
            }
        });
        secondaryActions.addView(torchButton, 0, new LinearLayout.LayoutParams(0, -2, 1));

        FrameLayout.LayoutParams bhLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        bottomHud.addView(status);
        tab.addView(bottomHud, bhLp);

        return tab;
    }

    private void toggleHud() {
        hudVisible = !hudVisible;
        int vis = hudVisible ? View.VISIBLE : View.GONE;
        if (topHud != null) topHud.setVisibility(vis);
        if (bottomHud != null) bottomHud.setVisibility(vis);
    }

    private View buildFiltersTab() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout headRow = row();
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(0, 0, 0, dp(12));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.rightMargin = dp(10);
        headRow.addView(hamburgerButton(), hLp);
        TextView heading = text(getString(R.string.filter_label), 22);
        heading.setTextColor(TEXT_WHITE);
        heading.setAccessibilityHeading(true);
        heading.setTypeface(null, Typeface.BOLD);
        headRow.addView(heading, weight());
        container.addView(headRow);

        MagnifierEngine.Filter[] values = MagnifierEngine.Filter.values();
        for (int i = 0; i < values.length; i++) {
            LinearLayout gridRow = row();
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(10);

            gridRow.addView(createFilterCard(values[i], i), weight());
            container.addView(gridRow, rowLp);
        }

        scroll.addView(container);
        return scroll;
    }

    private LinearLayout createFilterCard(MagnifierEngine.Filter filter, int index) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 14));

        int[] swatchColors = index < FILTER_SWATCHES.length ? FILTER_SWATCHES[index] : new int[]{0xff18181b, 0xffffffff};
        TextView swatch = new TextView(this);
        swatch.setText(R.string.sample_letters);
        swatch.setTextSize(14);
        swatch.setTypeface(null, Typeface.BOLD);
        swatch.setGravity(Gravity.CENTER);
        swatch.setTextColor(swatchColors[1]);
        swatch.setBackground(pillDrawable(swatchColors[0], BORDER_GREEN, 8));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        swLp.rightMargin = dp(10);
        swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(swatch, swLp);

        int[] labels = filterLabels();
        TextView label = text(getString(labels[index]), 14);
        card.setFocusable(true);
        card.setContentDescription(label.getText());
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(label, weight());

        card.setOnClickListener(v -> {
            if (service != null) service.setFilter(filter);
            updateFilterCards(filter);
            selectTab(0);
        });
        filterCards.add(card);
        return card;
    }

    private View buildServerTab() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout headRow = row();
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(0, 0, 0, dp(12));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.rightMargin = dp(10);
        headRow.addView(hamburgerButton(), hLp);
        TextView heading = text(getString(R.string.tab_server), 22);
        heading.setTextColor(TEXT_WHITE);
        heading.setAccessibilityHeading(true);
        heading.setTypeface(null, Typeface.BOLD);
        headRow.addView(heading, weight());
        container.addView(headRow);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        address = text(getString(R.string.browser_off), 14);
        address.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        address.setTextIsSelectable(true);
        address.setPadding(0, 0, 0, dp(12));
        card.addView(address);

        serverButton = pillButton(getString(R.string.browser_start));
        serverButton.setOnClickListener(v -> toggleServer());
        videoShare = new android.widget.CheckBox(this);
        audioShare = new android.widget.CheckBox(this);
        videoShare.setText(R.string.video_share);
        audioShare.setText(R.string.audio_share);
        for (var option : new android.widget.CheckBox[]{videoShare, audioShare}) {
            option.setTextSize(18);
            option.setMinHeight(dp(54));
            option.setTextColor(TEXT_WHITE);
            card.addView(option);
        }
        micState = text(getString(R.string.mic_off), 16);
        micState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(micState);
        card.addView(text(getString(R.string.layout), 16));
        orientationChoice = new Spinner(this);
        orientationChoice.setContentDescription(getString(R.string.layout));
        orientationChoice.setAdapter(adapter(Arrays.asList(getString(R.string.auto_mode),
                getString(R.string.portrait), getString(R.string.landscape))));
        orientationChoice.setMinimumHeight(dp(52));
        orientationChoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> p) {}
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (service != null && service.layoutMode() != pos) service.setLayoutMode(pos);
            }
        });
        card.addView(orientationChoice);

        TextView micTitle = text(getString(R.string.mic_select), 13);
        micTitle.setTextColor(TEXT_WHITE);
        micTitle.setPadding(0, dp(16), 0, dp(6));
        card.addView(micTitle);

        micSpinner = new Spinner(this);
        micSpinner.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 10));
        micSpinner.setAdapter(adapter(new ArrayList<>()));
        micSpinner.setMinimumHeight(dp(52));
        micSpinner.setContentDescription(getString(R.string.mic_select));
        card.addView(micSpinner);
        micSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> p) {}
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (service != null && !service.isServerRunning() && pos >= 0 && pos <= micDevices.size()) {
                    service.setMicrophoneDevice(pos == 0 ? MicrophoneCapture.SYSTEM_DEFAULT
                            : micDevices.get(pos - 1).getId());
                }
            }
        });

        TextView note = text(getString(R.string.network_notice), 12);
        note.setTextColor(TEXT_WHITE);
        note.setPadding(0, dp(16), 0, dp(18));
        card.addView(note);
        card.addView(serverButton);

        container.addView(card);
        scroll.addView(container);
        return scroll;
    }

    private View buildInfoTab() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout headRow = row();
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(0, 0, 0, dp(8));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.rightMargin = dp(10);
        headRow.addView(hamburgerButton(), hLp);
        TextView heading = text("ZoomCraft", 22);
        heading.setTextColor(TEXT_WHITE);
        heading.setAccessibilityHeading(true);
        heading.setTypeface(null, Typeface.BOLD);
        headRow.addView(heading, weight());
        container.addView(headRow);

        LinearLayout about = infoSection(container, R.string.info_about);
        about.addView(text(getString(R.string.info_intro), 17));
        String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unavailable) {
            version = getString(R.string.diagnostics_unavailable);
        }
        TextView versionView = text(getString(R.string.info_version, version), 15);
        versionView.setTextColor(TEXT_WHITE);
        about.addView(versionView);

        LinearLayout help = infoSection(container, R.string.info_help);
        help.addView(text(getString(R.string.shortcut_description), 16));
        Button accessibility = outlinedButton(getString(R.string.shortcut_button));
        accessibility.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (android.content.ActivityNotFoundException e) {
                showMessage(R.string.shortcut_description, true);
            }
        });
        help.addView(accessibility);

        LinearLayout diagnosticsSection = infoSection(container, R.string.diagnostics);
        diagnosticsSection.addView(text(getString(R.string.info_diagnostics), 16));
        Button diagnostics = outlinedButton(getString(R.string.diagnostics));
        diagnostics.setOnClickListener(v -> showDiagnostics());
        diagnosticsSection.addView(diagnostics);

        LinearLayout project = infoSection(container, R.string.info_project);
        project.addView(text(getString(R.string.info_project_description), 16));
        addInfoLink(project, R.string.info_author, "https://github.com/ZeroDot1");
        addInfoLink(project, R.string.info_source, "https://github.com/ZeroDot1/ZoomCraft");
        addInfoLink(project, R.string.info_issues, "https://github.com/ZeroDot1/ZoomCraft/issues");
        addInfoLink(project, R.string.info_pulls, "https://github.com/ZeroDot1/ZoomCraft/pulls");
        addInfoLink(project, R.string.support, "https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/");
        addInfoLink(project, R.string.info_website, "https://zerodot1.github.io/ZoomCraft/");

        LinearLayout legal = infoSection(container, R.string.info_legal);
        legal.addView(text(getString(R.string.info_privacy), 16));
        Button license = outlinedButton(getString(R.string.license_button));
        license.setOnClickListener(v -> showLicense());
        legal.addView(license);

        scroll.addView(container);
        return scroll;
    }

    private LinearLayout infoSection(LinearLayout parent, int title) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 16));
        section.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView heading = text(getString(title), 20);
        heading.setTextColor(TEXT_WHITE);
        heading.setAccessibilityHeading(true);
        heading.setTypeface(null, Typeface.BOLD);
        section.addView(heading);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        parent.addView(section, params);
        return section;
    }

    private void addInfoLink(LinearLayout section, int label, String url) {
        Button link = outlinedButton(getString(label));
        link.setTextColor(ACCENT_GREEN);
        link.setPaintFlags(link.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        link.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
            catch (android.content.ActivityNotFoundException e) {
                showMessage(url, true);
            }
        });
        section.addView(link);
    }

    private String diagnosticsText() {
        if (service == null || service.metrics() == null) return getString(R.string.diagnostics_unavailable);
        RenderMetrics.Snapshot sample = service.metrics();
        android.os.PowerManager power = getSystemService(android.os.PowerManager.class);
        int thermal = power == null ? -1 : power.getCurrentThermalStatus();
        int[] thermalLabels = {R.string.thermal_none, R.string.thermal_light, R.string.thermal_moderate,
                R.string.thermal_severe, R.string.thermal_critical, R.string.thermal_emergency, R.string.thermal_shutdown};
        String thermalText = thermal >= 0 && thermal < thermalLabels.length
                ? getString(thermalLabels[thermal]) : getString(R.string.diagnostics_unavailable);
        String stream = sample.streamWidth() > 0
                ? getString(R.string.diagnostics_size, sample.streamWidth(), sample.streamHeight())
                : getString(R.string.diagnostics_unavailable);
        return getString(R.string.diagnostics_report,
                getString(R.string.diagnostics_size, sample.cameraWidth(), sample.cameraHeight()),
                sample.fps(), stream, thermalText,
                getString(service.isServerRunning() ? R.string.diagnostics_on : R.string.diagnostics_off));
    }

    private void showDiagnostics() {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.diagnostics)
                .setMessage(diagnosticsText()).setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.diagnostics_refresh, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v -> dialog.setMessage(diagnosticsText())));
        dialog.show();
    }

    private void selectTab(int index) {
        activeTab = index;
        if (index == 2 && service != null && !service.isServerRunning()) setMicrophones();
        for (int i = 0; i < 4; i++) {
            tabPages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            boolean selected = i == index;
            tabButtons[i].setSelected(selected);
            tabButtons[i].setBackground(pillDrawable(Color.BLACK, selected ? ACCENT_GREEN : BORDER_GREEN, 12));
            tabButtons[i].setTextColor(TEXT_WHITE);
        }
    }

    private boolean panStill(int direction) {
        if (service == null || !service.isFrozen()) return false;
        float limit = frozenZoom - 1;
        float dx = direction == R.string.pan_left ? 0.3f : direction == R.string.pan_right ? -0.3f : 0;
        float dy = direction == R.string.pan_up ? -0.3f : direction == R.string.pan_down ? 0.3f : 0;
        frozenPanX = Math.max(-limit, Math.min(limit, frozenPanX + dx));
        frozenPanY = Math.max(-limit, Math.min(limit, frozenPanY + dy));
        service.setFrozenTransform(frozenZoom, frozenPanX, frozenPanY);
        return true;
    }

    private void syncFreeze() {
        boolean frozen = service.isFrozen();
        if (!frozen) {
            frozenZoom = 1;
            frozenPanX = frozenPanY = 0;
            if (!hudVisible) toggleHud();
        }
        preview.setFocusable(frozen);
        cameraSpinner.setEnabled(!frozen);
        focusButton.setEnabled(!frozen);
        torchButton.setEnabled(true);
        saveButton.setVisibility(View.VISIBLE);
        zoomBar.setMax(frozen ? 90 : 150);
        zoomBar.setProgress(Math.round(((frozen ? frozenZoom : service.getZoom()) - 1f) * 10f));
    }

    private void syncUiFromService() {
        if (service == null) return;
        float z = service.getZoom();
        zoomBar.setProgress(Math.round((z - 1f) * 10f));
        zoomLabel.setText(getString(R.string.zoom_value, z));
        updateFilterCards(service.getFilter());
        mirrorBtn.setSelected(service.isMirrored());
        syncFreeze();
        freezeButton.setText(service.isFrozen() ? getString(R.string.live) : getString(R.string.freeze));
        torchButton.setText(service.isTorch() ? getString(R.string.torch_on) : getString(R.string.torch_off));
        onServerStateChanged(service.isServerRunning(), service.getServerUrls());
    }

    private void updateFilterCards(MagnifierEngine.Filter active) {
        MagnifierEngine.Filter[] values = MagnifierEngine.Filter.values();
        for (int i = 0; i < filterCards.size() && i < values.length; i++) {
            boolean selected = values[i] == active;
            filterCards.get(i).setSelected(selected);
            filterCards.get(i).setBackground(pillDrawable(
                    Color.BLACK,
                    selected ? ACCENT_GREEN : BORDER_GREEN,
                    14));
        }
    }

    @Override
    public void onStatus(AppStatus status) {
        String message = statusText(status);
        showStatus(message);
        if (activeTab == 2 && status.isError()) {
            showMessage(message, true);
            if (service != null && !service.micActive()) micState.setText(R.string.mic_off);
        }
    }

    @Override public void onLightingWarning(int condition) {
        showMessage(condition == 1 ? R.string.too_dark : R.string.too_bright, false);
    }

    @Override public void onFocusResult(boolean focused) {
        if (focused && getPreferences(MODE_PRIVATE).getBoolean("focus_haptics", true)) {
            focusButton.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
        } else if (!focused) {
            showStatus(getString(R.string.focus_failed));
        }
    }

    @Override
    public void onCameraIds(String[] ids) {
        if (ids.length == 0) {
            showStatus(getString(R.string.camera_missing));
            return;
        }
        List<String> labels = new ArrayList<>();
        for (String id : ids) {
            labels.add(getString(id.contains("#") ? R.string.multi_camera_id : R.string.camera_id, id));
        }
        cameraAdapter.clear();
        cameraAdapter.addAll(labels);
        cameraAdapter.notifyDataSetChanged();
        if (service != null && service.getSelectedCamera() != null) {
            int idx = Arrays.asList(ids).indexOf(service.getSelectedCamera());
            if (idx >= 0) cameraSpinner.setSelection(idx);
        }
    }

    @Override
    public void onServerStateChanged(boolean running, String urls) {
        serverButton.setEnabled(true);
        videoShare.setEnabled(!running);
        audioShare.setEnabled(!running);
        micSpinner.setEnabled(!running);
        if (running && service != null && !urls.isEmpty()) {
            videoShare.setChecked(service.sharesVideo());
            audioShare.setChecked(service.allowsMic());
            micState.setText(service.micActive() ? R.string.mic_on : R.string.mic_off);
        } else micState.setText(R.string.mic_off);
        if (running) {
            address.setText(getString(R.string.browser_open, urls));
            if (!urls.isEmpty() && !urls.equals(copiedServerUrls)) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("ZoomCraft browser address", urls));
                    copiedServerUrls = urls;
                    showMessage(R.string.clipboard_copied, false);
                }
            }
            serverButton.setTextColor(TEXT_WHITE);
            serverButton.setText(getString(R.string.browser_stop));
            serverButton.setBackground(pillDrawable(Color.BLACK, ACCENT_GREEN, 12));
        } else {
            copiedServerUrls = "";
            address.setText(getString(R.string.browser_off));
            serverButton.setText(getString(R.string.browser_start));
            serverButton.setTextColor(TEXT_WHITE);
            serverButton.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 12));
        }
    }

    @Override
    public void onRemoteControl(String command, String value) {
        if (service == null) return;
        switch (command) {
            case "profile":
                syncUiFromService();
                break;
            case "zoom":
                float z = service.getZoom();
                zoomBar.setProgress(Math.round((z - 1f) * 10f));
                zoomLabel.setText(getString(R.string.zoom_value, z));
                break;
            case "filter":
                updateFilterCards(service.getFilter());
                break;
            case "freeze":
                freezeButton.setText(service.isFrozen() ? getString(R.string.live) : getString(R.string.freeze));
                syncFreeze();
                break;
            case "torch":
                torchButton.setText(service.isTorch() ? getString(R.string.torch_on) : getString(R.string.torch_off));
                break;
            case "cameraId":
                String[] ids = service.getCameraIds();
                int idx = Arrays.asList(ids).indexOf(value);
                if (idx >= 0) cameraSpinner.setSelection(idx);
                break;
            case "layout":
                orientationChoice.setSelection(service.layoutMode());
                break;
            case "mirror":
                mirrorBtn.setSelected(service.isMirrored());
                break;
            case "mic":
                micState.setText(service.micActive() ? R.string.mic_on : R.string.mic_off);
                break;
        }
    }

    private void restoreInput() {
        if (service == null) return;
        int position = 0;
        for (int i = 0; i < micDevices.size(); i++)
            if (micDevices.get(i).getId() == service.getMicDeviceId()) position = i + 1;
        micSpinner.setSelection(position);
    }

    private void setMicrophones() {
        new Thread(() -> {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            List<AudioDeviceInfo> found = new ArrayList<>();
            if (am != null) {
                found.addAll(Arrays.asList(am.getDevices(AudioManager.GET_DEVICES_INPUTS)));
            }
            ui.post(() -> {
                micDevices.clear();
                micDevices.addAll(found);
                List<String> labels = new ArrayList<>();
                for (AudioDeviceInfo d : micDevices) {
                    labels.add(d.getProductName() + " · " + d.getId());
                }
                labels.add(0, getString(R.string.mic_default));
                @SuppressWarnings("unchecked")
                ArrayAdapter<String> a = (ArrayAdapter<String>) micSpinner.getAdapter();
                a.clear();
                a.addAll(labels);
                a.notifyDataSetChanged();
                restoreInput();
            });
        }, "ZoomCraft-AudioDevices").start();
    }

    private void toggleServer() {
        if (service == null) return;
        if (service.isServerRunning()) {
            service.stopServer();
            return;
        }
        if (!getPreferences(MODE_PRIVATE).getBoolean("notification_requested", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notification_requested", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 710);
            return;
        }
        if (videoShare.isChecked() && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            waitingForCamera = true;
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
            return;
        }
        if (audioShare.isChecked()) {
            int pos = micSpinner.getSelectedItemPosition() - 1;
            if (pos < -1 || pos >= micDevices.size()) {
                showStatus(getString(R.string.status_mic_unavailable));
                return;
            }
            service.setMicrophoneDevice(pos == -1 ? MicrophoneCapture.SYSTEM_DEFAULT : micDevices.get(pos).getId());
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
                return;
            }
        }
        if (checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            waitingForServerPermission = true;
            serverButton.setEnabled(false);
            requestPermissions(new String[]{LOCAL_NETWORK_PERMISSION}, NETWORK_PERMISSION);
            return;
        }
        serverButton.setEnabled(false);
        boolean video = videoShare.isChecked();
        boolean audio = audioShare.isChecked();
        videoShare.setEnabled(false);
        audioShare.setEnabled(false);
        micSpinner.setEnabled(false);
        loadLicense(license -> {
            if (service != null && !isFinishing() && !isDestroyed()) {
                service.startServer(license, video, audio);
            }
        });
    }

    private ArrayAdapter<String> adapter(List<String> values) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView v = (TextView) super.getView(position, convertView, parent);
                v.setTextColor(TEXT_WHITE);
                v.setTextSize(16);
                baseSizes.remove(v);
                scaleControls(v);
                v.setPadding(dp(8), dp(6), dp(8), dp(6));
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView v = (TextView) super.getDropDownView(position, convertView, parent);
                v.setTextColor(TEXT_WHITE);
                v.setTextSize(16 * controlScale);
                v.setBackgroundColor(Color.BLACK);
                return v;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return a;
    }

    private GradientDrawable pillDrawable(int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private Button pillButton(String value) {
        Button b = new Button(this);
        b.setMinHeight(dp(52));
        b.setTextSize(17);
        b.setText(value);
        b.setTextColor(TEXT_WHITE);
        b.setAllCaps(false);
        b.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 12));
        return b;
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(TEXT_WHITE);
        t.setTextSize(Math.max(16, size));
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }


    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void showMessage(int resource, boolean longer) {
        showMessage(getString(resource), longer);
    }

    private void showMessage(String message, boolean longer) {
        if (contentRoot == null || isFinishing() || isDestroyed()) return;
        if (feedback == null) {
            feedback = new TextView(this);
            feedback.setTextColor(TEXT_WHITE);
            feedback.setBackground(pillDrawable(Color.BLACK, BORDER_GREEN, 12));
            feedback.setPadding(dp(12), dp(8), dp(12), dp(8));
            feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            feedback.setElevation(dp(4));
            feedback.setVisibility(View.GONE);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            params.setMargins(dp(12), dp(64), dp(12), 0);
            contentRoot.addView(feedback, params);
        }
        feedback.removeCallbacks(hideFeedback);
        feedback.setText(message);
        feedback.setVisibility(View.VISIBLE);
        feedback.postDelayed(hideFeedback, longer ? 3500 : 2200);
    }

    private void showStatus(String message) {
        if (status != null) {
            status.setText(message);
            status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private String statusText(AppStatus status) {
        int resource = switch (status.code()) {
            case NONE -> 0;
            case CAMERA_CONTROL_FAILED -> R.string.status_camera_control_failed;
            case CAMERA_MONITOR_FAILED -> R.string.status_camera_monitor_failed;
            case CAMERA_LIST_FAILED -> R.string.status_camera_list_failed;
            case GPU_UNAVAILABLE -> R.string.status_gpu_unavailable;
            case GPU_PREPARING -> R.string.status_gpu_preparing;
            case CAMERA_START_FAILED -> R.string.status_camera_start_failed;
            case CAMERA_CONFIG_FAILED -> R.string.status_camera_config_failed;
            case CAMERA_DISCONNECTED -> R.string.status_camera_disconnected;
            case CAMERA_ERROR -> R.string.status_camera_error;
            case CAMERA_UNAVAILABLE -> R.string.status_camera_unavailable;
            case FIXED_FOCUS -> R.string.fixed_focus;
            case FOCUS_FAILED -> R.string.focus_failed;
            case GPU_INIT_FAILED -> R.string.status_gpu_init_failed;
            case GPU_RENDER_FAILED -> R.string.status_gpu_render_failed;
            case GPU_STREAM_REDUCED -> R.string.status_gpu_stream_reduced;
            case STREAM_MEMORY -> R.string.status_stream_memory;
            case MIC_UNAVAILABLE -> R.string.status_mic_unavailable;
            case SERVER_ACTIVE -> R.string.status_server_active;
            case SERVER_INTERRUPTED -> R.string.status_server_interrupted;
            case SERVER_STOPPED -> R.string.status_server_stopped;
            case SERVER_START_FAILED -> R.string.start_failed;
            case CAMERA_PERMISSION_DENIED -> R.string.status_camera_permission_denied;
            case MIC_PERMISSION_DENIED -> R.string.status_mic_permission_denied;
            case LAN_PERMISSION_DENIED -> R.string.status_lan_permission_denied;
        };
        if (resource == 0) return "";
        return switch (status.code()) {
            case CAMERA_ERROR, SERVER_ACTIVE -> getString(resource, status.detail());
            default -> getString(resource);
        };
    }

    private interface LicenseCallback {
        void loaded(String text);
    }

    private void loadLicense(LicenseCallback callback) {
        new Thread(() -> {
            String value;
            try (InputStream in = getAssets().open("LICENSE")) {
                value = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                value = getString(R.string.license_load_error);
            }
            String finalValue = value;
            ui.post(() -> callback.loaded(finalValue));
        }, "ZoomCraft-License").start();
    }

    private void showLicense() {
        loadLicense(value -> {
            TextView body = text(getString(R.string.legal_intro) + value, 14);
            body.setTextIsSelectable(true);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(Color.BLACK);
            scroll.addView(body);
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(R.string.license_title)
                    .setView(scroll)
                    .setPositiveButton(R.string.license_close, null)
                    .show();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 710 && service != null && !service.isServerRunning()) toggleServer();
        if (requestCode == CAMERA_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                if (service != null) service.startCameraIfPermitted();
                if (waitingForCamera) toggleServer();
            } else {
                onStatus(AppStatus.of(AppStatus.Code.CAMERA_PERMISSION_DENIED));
            }
            waitingForCamera = false;
        }
        if (requestCode == MIC_PERMISSION) {
            boolean yes = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            if (!yes) onStatus(AppStatus.of(AppStatus.Code.MIC_PERMISSION_DENIED));
            else if (service != null && !service.isServerRunning()) toggleServer();
        }
        if (requestCode == NETWORK_PERMISSION) {
            boolean yes = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            serverButton.setEnabled(true);
            if (yes && waitingForServerPermission) {
                toggleServer();
            } else if (!yes) {
                onStatus(AppStatus.of(AppStatus.Code.LAN_PERMISSION_DENIED));
            }
            waitingForServerPermission = false;
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (service != null) service.refreshRotation();
    }

    @Override
    protected void onStart() {
        super.onStart();
        bound = bindService(new Intent(this, ZoomCraftService.class), connection, BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        if (service != null) {
            service.setUiCallback(null);
            service.detachPreview();
            service.stopCameraIfServerOff();
        }
        if (bound) {
            unbindService(connection);
            bound = false;
        }
        service = null;
        super.onStop();
    }
}
