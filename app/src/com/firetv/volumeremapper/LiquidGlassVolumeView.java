package com.firetv.volumeremapper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Custom Canvas-rendered Apple Liquid Glass inspired volume HUD pill
 * designed for Fire TV (Android 9 / API 28).
 */
public class LiquidGlassVolumeView extends View {
    private float displayedProgress = 100f;
    private int targetVolume = 100;
    private ValueAnimator progressAnimator;

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassBodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specularRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint muteSlashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF pillRect = new RectF();
    private final RectF sheenRect = new RectF();
    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();
    private final RectF waveRect = new RectF();
    private final Path speakerPath = new Path();
    private final Path clipPillPath = new Path();

    private final float padShadow;
    private final float pillW;
    private final float pillH;
    private final float trackH;

    public LiquidGlassVolumeView(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // enables clean soft shadow & glow on API 28

        padShadow = dp(18);
        pillW = dp(336);
        pillH = dp(58);
        trackH = dp(9);

        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.parseColor("#30000000"));
        shadowPaint.setShadowLayer(dp(14), 0, dp(6), Color.parseColor("#66000000"));

        glassBodyPaint.setStyle(Paint.Style.FILL);
        topSheenPaint.setStyle(Paint.Style.FILL);

        outerRimPaint.setStyle(Paint.Style.STROKE);
        outerRimPaint.setStrokeWidth(dp(1));
        outerRimPaint.setColor(Color.parseColor("#38000000"));

        specularRimPaint.setStyle(Paint.Style.STROKE);
        specularRimPaint.setStrokeWidth(dp(1.35f));

        trackBgPaint.setStyle(Paint.Style.FILL);
        trackBgPaint.setColor(Color.parseColor("#2AFFFFFF"));

        trackHighlightPaint.setStyle(Paint.Style.STROKE);
        trackHighlightPaint.setStrokeWidth(dp(0.8f));
        trackHighlightPaint.setColor(Color.parseColor("#26FFFFFF"));

        fillPaint.setStyle(Paint.Style.FILL);

        fillGlowPaint.setStyle(Paint.Style.FILL);
        fillGlowPaint.setColor(Color.parseColor("#44FFFFFF"));
        fillGlowPaint.setShadowLayer(dp(6), 0, 0, Color.parseColor("#66E0F2FE"));

        iconFillPaint.setStyle(Paint.Style.FILL);
        iconFillPaint.setColor(Color.parseColor("#F8FAFC"));

        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        iconStrokePaint.setStrokeWidth(dp(2.0f));
        iconStrokePaint.setColor(Color.parseColor("#EEF6FF"));

        muteSlashPaint.setStyle(Paint.Style.STROKE);
        muteSlashPaint.setStrokeCap(Paint.Cap.ROUND);
        muteSlashPaint.setStrokeWidth(dp(2.2f));
        muteSlashPaint.setColor(Color.parseColor("#FF7A7A"));

        textPaint.setColor(Color.parseColor("#F8FAFC"));
        textPaint.setTextSize(sp(16));
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setShadowLayer(dp(2), 0, dp(1), Color.parseColor("#44000000"));
    }

    public void setVolume(int percent, boolean animate) {
        int clamped = Math.max(0, Math.min(100, percent));
        targetVolume = clamped;
        if (progressAnimator != null) {
            progressAnimator.cancel();
        }
        if (!animate || Math.abs(displayedProgress - clamped) < 0.5f) {
            displayedProgress = clamped;
            invalidate();
            return;
        }
        progressAnimator = ValueAnimator.ofFloat(displayedProgress, clamped);
        progressAnimator.setDuration(90L);
        progressAnimator.setInterpolator(new DecelerateInterpolator());
        progressAnimator.addUpdateListener(anim -> {
            displayedProgress = (Float) anim.getAnimatedValue();
            invalidate();
        });
        progressAnimator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = (int) Math.ceil(pillW + padShadow * 2);
        int h = (int) Math.ceil(pillH + padShadow * 2);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float left = padShadow;
        float top = padShadow;
        float right = left + pillW;
        float bottom = top + pillH;
        pillRect.set(left, top, right, bottom);

        // Translucent smoked-ice liquid glass body
        glassBodyPaint.setShader(new LinearGradient(
                left, top, left, bottom,
                new int[]{
                        Color.parseColor("#7E242B38"),
                        Color.parseColor("#66151A24"),
                        Color.parseColor("#781B2230")
                },
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));

        // Upper liquid specular reflection
        sheenRect.set(left + dp(3), top + dp(1.5f), right - dp(3), top + pillH * 0.52f);
        topSheenPaint.setShader(new LinearGradient(
                left, top, left, top + pillH * 0.52f,
                new int[]{
                        Color.parseColor("#3DFFFFFF"),
                        Color.parseColor("#12E2F1FF"),
                        Color.parseColor("#00FFFFFF")
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP
        ));

        // Angled refractive glass rim highlight (top-left bright, bottom-right subtle ice catchlight)
        specularRimPaint.setShader(new LinearGradient(
                left, top, right, bottom,
                new int[]{
                        Color.parseColor("#B8FFFFFF"),
                        Color.parseColor("#38D6ECFF"),
                        Color.parseColor("#1EFFFFFF"),
                        Color.parseColor("#70CAE6FF")
                },
                new float[]{0f, 0.35f, 0.68f, 1f},
                Shader.TileMode.CLAMP
        ));

        // Track geometry
        float trackLeft = left + dp(56);
        float trackRight = right - dp(54);
        float trackTop = top + (pillH - trackH) / 2f;
        trackRect.set(trackLeft, trackTop, trackRight, trackTop + trackH);

        // Pearlescent white liquid slider fill
        fillPaint.setShader(new LinearGradient(
                trackLeft, trackTop, trackLeft, trackTop + trackH,
                new int[]{
                        Color.parseColor("#FFFFFFFF"),
                        Color.parseColor("#E6EAF4FF")
                },
                null,
                Shader.TileMode.CLAMP
        ));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float r = pillH / 2f;

        // 1. Soft floating ambient shadow
        canvas.drawRoundRect(pillRect, r, r, shadowPaint);

        // 2. Translucent glass capsule body + clipped top liquid sheen
        canvas.drawRoundRect(pillRect, r, r, glassBodyPaint);

        clipPillPath.reset();
        clipPillPath.addRoundRect(pillRect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPillPath);
        canvas.drawRoundRect(sheenRect, r * 0.85f, r * 0.85f, topSheenPaint);
        canvas.restore();

        // 3. Outer subtle shadow border + inner refractive specular glass rim
        canvas.drawRoundRect(pillRect, r, r, outerRimPaint);
        RectF innerRim = new RectF(
                pillRect.left + dp(0.9f),
                pillRect.top + dp(0.9f),
                pillRect.right - dp(0.9f),
                pillRect.bottom - dp(0.9f)
        );
        canvas.drawRoundRect(innerRim, r - dp(0.9f), r - dp(0.9f), specularRimPaint);

        // 4. SF-Symbols-inspired speaker icon on left
        drawSpeakerIcon(canvas, pillRect.left + dp(24), pillRect.centerY(), targetVolume);

        // 5. Recessed glass track + luminous liquid fill
        float tr = trackH / 2f;
        canvas.drawRoundRect(trackRect, tr, tr, trackBgPaint);
        canvas.drawRoundRect(trackRect, tr, tr, trackHighlightPaint);

        float ratio = Math.max(0f, Math.min(1f, displayedProgress / 100f));
        if (ratio > 0.002f) {
            float fillW = Math.max(trackH, trackRect.width() * ratio);
            fillRect.set(trackRect.left, trackRect.top, trackRect.left + fillW, trackRect.bottom);
            canvas.drawRoundRect(fillRect, tr, tr, fillGlowPaint);
            canvas.drawRoundRect(fillRect, tr, tr, fillPaint);
        }

        // 6. Clean tabular percentage readout on right
        String label = String.valueOf(targetVolume);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, pillRect.right - dp(20), textY, textPaint);
    }

    private void drawSpeakerIcon(Canvas canvas, float cx, float cy, int vol) {
        // Speaker body (left-anchored around cx)
        float bodyL = cx - dp(7);
        float bodyR = cx - dp(2.5f);
        float coneR = cx + dp(3.0f);
        float halfBody = dp(3.6f);
        float halfCone = dp(7.6f);

        speakerPath.reset();
        speakerPath.moveTo(bodyL, cy - halfBody);
        speakerPath.lineTo(bodyR, cy - halfBody);
        speakerPath.lineTo(coneR, cy - halfCone);
        speakerPath.lineTo(coneR, cy + halfCone);
        speakerPath.lineTo(bodyR, cy + halfBody);
        speakerPath.lineTo(bodyL, cy + halfBody);
        speakerPath.close();

        iconFillPaint.setAlpha(vol == 0 ? 150 : 245);
        canvas.drawPath(speakerPath, iconFillPaint);

        if (vol == 0) {
            // Crisp mute slash
            canvas.drawLine(cx - dp(8.5f), cy - dp(8.5f), cx + dp(10.5f), cy + dp(8.5f), muteSlashPaint);
            return;
        }

        // Dynamic sound waves (1, 2, or 3 arcs based on volume)
        int waves = vol <= 33 ? 1 : (vol <= 66 ? 2 : 3);
        float waveOriginX = coneR - dp(1.0f);
        for (int i = 1; i <= waves; i++) {
            float radius = dp(4.2f + i * 3.6f);
            waveRect.set(
                    waveOriginX - radius,
                    cy - radius,
                    waveOriginX + radius,
                    cy + radius
            );
            iconStrokePaint.setAlpha(i == 1 ? 245 : (i == 2 ? 205 : 165));
            canvas.drawArc(waveRect, -42f, 84f, false, iconStrokePaint);
        }
    }

    private float dp(float v) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
