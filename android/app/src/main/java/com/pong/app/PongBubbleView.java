package com.pong.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Native, compact Pong head for the floating overlay (like the Android accessibility button).
 * Drawn with Canvas so it is light and always responsive over other apps.
 * Coordinates are fractions of the view size S, so the art scales with the bubble.
 */
public class PongBubbleView extends View {

    private static final int WHITE = 0xFFF7FBFD;
    private static final int EDGE = 0xFFB6C8D2;
    private static final int ANTENNA = 0xFFB9C9D3;
    private static final int CYAN = 0xFF7FEAF8;
    private static final int VISOR = 0xFF0F1A24;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private float phase = 0f;     // 0..1, drives the hover bob and antenna glow
    private boolean open = false; // true while the quick menu is open: wide, round eyes
    private final ValueAnimator anim;

    public PongBubbleView(Context context) {
        super(context);
        fill.setStyle(Paint.Style.FILL);
        edge.setStyle(Paint.Style.STROKE);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.FILL);
        face.setStyle(Paint.Style.STROKE);
        face.setStrokeCap(Paint.Cap.ROUND);
        face.setColor(CYAN);

        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2400);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        anim.cancel();
        super.onDetachedFromWindow();
    }

    public void setOpen(boolean value) {
        open = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float bob = (float) Math.sin(phase * 2 * Math.PI) * 0.025f * s;
        float pulse = 0.5f + 0.5f * (float) Math.sin(phase * 2 * Math.PI);

        c.save();
        c.translate(0, bob);

        // Antennas with glowing tips
        line.setColor(ANTENNA);
        line.setStrokeWidth(0.05f * s);
        c.drawLine(0.38f * s, 0.24f * s, 0.30f * s, 0.10f * s, line);
        c.drawLine(0.62f * s, 0.24f * s, 0.70f * s, 0.10f * s, line);
        glow.setColor(CYAN);
        glow.setAlpha((int) (80 + 90 * pulse));
        c.drawCircle(0.30f * s, 0.10f * s, 0.12f * s, glow);
        c.drawCircle(0.70f * s, 0.10f * s, 0.12f * s, glow);
        fill.setColor(0xFF8FEFFA);
        c.drawCircle(0.30f * s, 0.10f * s, 0.055f * s, fill);
        c.drawCircle(0.70f * s, 0.10f * s, 0.055f * s, fill);

        // Ears
        drawEar(c, s, 0.13f, 0.53f);
        drawEar(c, s, 0.87f, 0.53f);

        // Head shell
        rect.set(0.14f * s, 0.22f * s, 0.86f * s, 0.84f * s);
        fill.setColor(WHITE);
        c.drawRoundRect(rect, 0.32f * s, 0.32f * s, fill);
        edge.setColor(EDGE);
        edge.setStrokeWidth(0.02f * s);
        c.drawRoundRect(rect, 0.32f * s, 0.32f * s, edge);

        // Visor
        rect.set(0.24f * s, 0.36f * s, 0.76f * s, 0.72f * s);
        fill.setColor(VISOR);
        c.drawRoundRect(rect, 0.18f * s, 0.18f * s, fill);

        // Face
        face.setStrokeWidth(0.045f * s);
        if (open) {
            fill.setColor(CYAN);
            c.drawCircle(0.36f * s, 0.50f * s, 0.065f * s, fill);
            c.drawCircle(0.64f * s, 0.50f * s, 0.065f * s, fill);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(0.38f * s, 0.48f * s, 0.02f * s, fill);
            c.drawCircle(0.66f * s, 0.48f * s, 0.02f * s, fill);
        } else {
            path.reset();
            path.moveTo(0.30f * s, 0.55f * s);
            path.quadTo(0.36f * s, 0.43f * s, 0.42f * s, 0.55f * s);
            path.moveTo(0.58f * s, 0.55f * s);
            path.quadTo(0.64f * s, 0.43f * s, 0.70f * s, 0.55f * s);
            c.drawPath(path, face);
        }
        path.reset();
        path.moveTo(0.40f * s, 0.63f * s);
        path.quadTo(0.50f * s, 0.71f * s, 0.60f * s, 0.63f * s);
        c.drawPath(path, face);

        c.restore();
    }

    private void drawEar(Canvas c, float s, float cx, float cy) {
        rect.set((cx - 0.07f) * s, (cy - 0.09f) * s, (cx + 0.07f) * s, (cy + 0.09f) * s);
        fill.setColor(WHITE);
        c.drawRoundRect(rect, 0.06f * s, 0.06f * s, fill);
        edge.setColor(EDGE);
        edge.setStrokeWidth(0.015f * s);
        c.drawRoundRect(rect, 0.06f * s, 0.06f * s, edge);
        edge.setColor(CYAN);
        edge.setStrokeWidth(0.02f * s);
        c.drawCircle(cx * s, cy * s, 0.025f * s, edge);
    }
}
