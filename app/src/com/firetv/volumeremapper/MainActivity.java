package com.firetv.volumeremapper;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView statusText;
    private TextView volumeText;
    private Button toggleButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        int pad = dp(32);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Fire TV Volume Remapper");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Fast Forward (>>) = Volume Up   |   Rewind (<<) = Volume Down");
        subtitle.setTextColor(Color.parseColor("#94A3B8"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(10), 0, dp(24));
        root.addView(subtitle);

        statusText = new TextView(this);
        statusText.setTextColor(Color.parseColor("#38BDF8"));
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        statusText.setGravity(Gravity.CENTER);
        root.addView(statusText);

        volumeText = new TextView(this);
        volumeText.setTextColor(Color.WHITE);
        volumeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
        volumeText.setGravity(Gravity.CENTER);
        volumeText.setPadding(0, dp(12), 0, dp(24));
        root.addView(volumeText);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        Button btnDown = makeButton("Vol -", v -> sendCmd("down"));
        Button btnMute = makeButton("Mute", v -> sendCmd("mute"));
        Button btnUp = makeButton("Vol +", v -> sendCmd("up"));
        toggleButton = makeButton("Remapping: ON", v -> sendCmd("toggle"));

        row.addView(btnDown);
        row.addView(btnMute);
        row.addView(btnUp);
        row.addView(toggleButton);
        root.addView(row);

        setContentView(root);
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
    }

    private Button makeButton(String label, android.view.View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setFocusable(true);
        b.setOnClickListener(v -> {
            listener.onClick(v);
            v.postDelayed(this::refreshUi, 150);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(8), 0, dp(8), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void sendCmd(String cmd) {
        Intent i = new Intent(VolumeAccessibilityService.ACTION_CONTROL);
        i.setPackage(getPackageName());
        i.putExtra(VolumeAccessibilityService.EXTRA_CMD, cmd);
        sendBroadcast(i);
    }

    private void refreshUi() {
        SharedPreferences prefs = getSharedPreferences(VolumeAccessibilityService.PREFS_NAME, MODE_PRIVATE);
        int vol = prefs.getInt(VolumeAccessibilityService.KEY_VOLUME, 100);
        boolean enabled = prefs.getBoolean(VolumeAccessibilityService.KEY_ENABLED, true);
        statusText.setText(VolumeAccessibilityService.isRunning
                ? "Service Status: ACTIVE"
                : "Service Status: INACTIVE (Enable via ADB)");
        volumeText.setText(vol == 0 ? "Muted (0%)" : vol + "%");
        toggleButton.setText(enabled ? "Remapping: ON" : "Remapping: OFF");
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
