package com.firetv.volumeremapper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.audiofx.DynamicsProcessing;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

public class VolumeAccessibilityService extends AccessibilityService {
    private static final String TAG = "FireTVVolRemap";
    public static final String PREFS_NAME = "vol_remap_prefs";
    public static final String KEY_VOLUME = "volume_percent";
    public static final String KEY_ENABLED = "remap_enabled";
    public static final String ACTION_CONTROL = "com.firetv.volumeremapper.ACTION_CONTROL";
    public static final String EXTRA_CMD = "cmd"; // "up", "down", "mute", "set", "toggle"
    public static final String EXTRA_VAL = "val";

    private static final int STEP = 1;
    private static final long INITIAL_HOLD_DELAY_MS = 320L;
    private static final long REPEAT_INTERVAL_MS = 65L;
    private static final long HIDE_DELAY_MS = 2000L;

    public static volatile boolean isRunning = false;

    private DynamicsProcessing dynamicsProcessing;
    private int currentVolume = 100;
    private int lastNonZeroVolume = 60;
    private boolean remapEnabled = true;

    private WindowManager windowManager;
    private LiquidGlassVolumeView overlayView;
    private boolean overlayAttached = false;
    private boolean overlayHiding = false;

    private int activeHoldKeyCode = 0;
    private int activeHoldDelta = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideOverlayRunnable = this::animateHideOverlay;
    private final Runnable holdRepeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (activeHoldDelta == 0) return;
            adjustVolume(activeHoldDelta, false);
            if ((activeHoldDelta > 0 && currentVolume < 100) || (activeHoldDelta < 0 && currentVolume > 0)) {
                handler.postDelayed(this, REPEAT_INTERVAL_MS);
            } else {
                savePrefs();
            }
        }
    };

    private final BroadcastReceiver controlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                applyVolumeGain(currentVolume);
                return;
            }
            if (ACTION_CONTROL.equals(action)) {
                String cmd = intent.getStringExtra(EXTRA_CMD);
                if ("up".equals(cmd)) {
                    adjustVolume(STEP, true);
                } else if ("down".equals(cmd)) {
                    adjustVolume(-STEP, true);
                } else if ("mute".equals(cmd)) {
                    toggleMute();
                } else if ("set".equals(cmd)) {
                    int val = intent.getIntExtra(EXTRA_VAL, currentVolume);
                    setVolume(val, true, true);
                } else if ("toggle".equals(cmd)) {
                    remapEnabled = !remapEnabled;
                    if (!remapEnabled) {
                        stopHoldRepeat();
                    }
                    savePrefs();
                }
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        isRunning = true;

        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            setServiceInfo(info);
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentVolume = prefs.getInt(KEY_VOLUME, 100);
        remapEnabled = prefs.getBoolean(KEY_ENABLED, true);
        if (currentVolume > 0) {
            lastNonZeroVolume = currentVolume;
        }

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        initDynamicsProcessing();
        applyVolumeGain(currentVolume);

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_CONTROL);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(controlReceiver, filter);

        Log.i(TAG, "VolumeAccessibilityService connected. Volume=" + currentVolume + "%, remapEnabled=" + remapEnabled);
    }

    private void initDynamicsProcessing() {
        releaseDynamicsProcessing();
        try {
            DynamicsProcessing.Config config = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,     // stereo
                    false, // preEqInUse
                    0,
                    false, // mbcInUse
                    0,
                    false, // postEqInUse
                    0,
                    true   // limiterInUse
            ).build();
            dynamicsProcessing = new DynamicsProcessing(0, 0, config);
            dynamicsProcessing.setEnabled(true);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to initialize DynamicsProcessing", t);
            dynamicsProcessing = null;
        }
    }

    private void releaseDynamicsProcessing() {
        if (dynamicsProcessing != null) {
            try {
                dynamicsProcessing.setEnabled(false);
                dynamicsProcessing.release();
            } catch (Throwable ignored) {
            }
            dynamicsProcessing = null;
        }
    }

    private void applyVolumeGain(int percent) {
        if (dynamicsProcessing == null) {
            initDynamicsProcessing();
        }
        if (dynamicsProcessing == null) return;

        float gainDb;
        if (percent <= 0) {
            gainDb = -100.0f;
        } else if (percent >= 100) {
            gainDb = 0.0f;
        } else {
            double ratio = percent / 100.0;
            gainDb = (float) (40.0 * Math.log10(ratio));
        }

        try {
            if (!dynamicsProcessing.getEnabled()) {
                dynamicsProcessing.setEnabled(true);
            }
            dynamicsProcessing.setInputGainAllChannelsTo(gainDb);
        } catch (Throwable t) {
            Log.w(TAG, "Retrying DynamicsProcessing after error", t);
            initDynamicsProcessing();
            if (dynamicsProcessing != null) {
                try {
                    dynamicsProcessing.setInputGainAllChannelsTo(gainDb);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void adjustVolume(int delta, boolean persistNow) {
        int next = Math.max(0, Math.min(100, currentVolume + delta));
        setVolume(next, true, persistNow);
    }

    private void toggleMute() {
        if (currentVolume > 0) {
            lastNonZeroVolume = currentVolume;
            setVolume(0, true, true);
        } else {
            setVolume(lastNonZeroVolume > 0 ? lastNonZeroVolume : 50, true, true);
        }
    }

    private void setVolume(int percent, boolean showOsd, boolean persistNow) {
        currentVolume = Math.max(0, Math.min(100, percent));
        if (currentVolume > 0) {
            lastNonZeroVolume = currentVolume;
        }
        if (persistNow) {
            savePrefs();
        }
        applyVolumeGain(currentVolume);
        if (showOsd) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                showOverlay(currentVolume);
            } else {
                handler.post(() -> showOverlay(currentVolume));
            }
        }
    }

    private void savePrefs() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_VOLUME, currentVolume)
                .putBoolean(KEY_ENABLED, remapEnabled)
                .apply();
    }

    private void startHoldRepeat(int keyCode, int delta) {
        handler.removeCallbacks(holdRepeatRunnable);
        activeHoldKeyCode = keyCode;
        activeHoldDelta = delta;
        adjustVolume(delta, false);
        handler.postDelayed(holdRepeatRunnable, INITIAL_HOLD_DELAY_MS);
    }

    private void stopHoldRepeat() {
        handler.removeCallbacks(holdRepeatRunnable);
        if (activeHoldDelta != 0) {
            activeHoldKeyCode = 0;
            activeHoldDelta = 0;
            savePrefs();
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (!remapEnabled || event == null) {
            return super.onKeyEvent(event);
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
            int delta = (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) ? STEP : -STEP;
            int action = event.getAction();
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0 && activeHoldKeyCode != code) {
                    startHoldRepeat(code, delta);
                }
            } else if (action == KeyEvent.ACTION_UP) {
                if (activeHoldKeyCode == code || activeHoldKeyCode == 0) {
                    stopHoldRepeat();
                }
            }
            return true;
        }
        return super.onKeyEvent(event);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private void ensureOverlayView() {
        if (overlayView == null) {
            overlayView = new LiquidGlassVolumeView(this);
        }
    }

    private void showOverlay(int percent) {
        if (windowManager == null) return;
        ensureOverlayView();

        boolean newlyAttached = !overlayAttached;
        if (!overlayAttached) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.y = dp(32);
            try {
                overlayView.setAlpha(0f);
                overlayView.setScaleX(0.90f);
                overlayView.setScaleY(0.90f);
                overlayView.setTranslationY(dp(12));
                windowManager.addView(overlayView, lp);
                overlayAttached = true;
            } catch (Throwable t) {
                Log.e(TAG, "Failed to show overlay", t);
                return;
            }
        }

        overlayView.setVolume(percent, !newlyAttached);

        if (newlyAttached || overlayHiding) {
            overlayHiding = false;
            overlayView.animate().cancel();
            overlayView.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(210L)
                    .setInterpolator(new OvershootInterpolator(0.8f))
                    .setListener(null)
                    .start();
        }

        handler.removeCallbacks(hideOverlayRunnable);
        handler.postDelayed(hideOverlayRunnable, HIDE_DELAY_MS);
    }

    private void animateHideOverlay() {
        if (!overlayAttached || overlayView == null) return;
        overlayHiding = true;
        overlayView.animate().cancel();
        overlayView.animate()
                .alpha(0f)
                .scaleX(0.94f)
                .scaleY(0.94f)
                .translationY(dp(8))
                .setDuration(240L)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (overlayHiding) {
                            overlayHiding = false;
                            removeOverlayImmediate();
                        }
                    }
                })
                .start();
    }

    private void removeOverlayImmediate() {
        if (overlayAttached && windowManager != null && overlayView != null) {
            overlayView.animate().cancel();
            try {
                windowManager.removeViewImmediate(overlayView);
            } catch (Throwable ignored) {
            }
            overlayAttached = false;
            overlayHiding = false;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        stopHoldRepeat();
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        stopHoldRepeat();
        handler.removeCallbacks(hideOverlayRunnable);
        removeOverlayImmediate();
        try {
            unregisterReceiver(controlReceiver);
        } catch (Throwable ignored) {
        }
        releaseDynamicsProcessing();
        super.onDestroy();
    }
}
