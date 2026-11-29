package il.morin.aromaplaylist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Small live 18-band equalizer. Heights are driven by microphone samples. */
public final class AudioMeterView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final float[] drawn = new float[AudioSpectrum.BARS];
    private final float[] target = new float[AudioSpectrum.BARS];
    private boolean listening;

    public AudioMeterView(Context context) {
        super(context);
        setContentDescription("מד עוצמת הקול הנקלט במיקרופון");
    }

    public void update(float[] values, boolean active) {
        listening = active;
        for (int i = 0; i < target.length; i++) {
            target[i] = active && values != null && i < values.length
                    ? Math.max(0f, Math.min(1f, values[i])) : 0f;
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float width = getWidth(), height = getHeight();
        final float padX = dp(14), padY = dp(13), gap = dp(5);
        final float barWidth = (width - padX * 2 - gap * (drawn.length - 1)) / drawn.length;
        if (barWidth <= 0 || height <= 0) return;

        boolean animating = false;
        for (int i = 0; i < drawn.length; i++) {
            drawn[i] += (target[i] - drawn[i]) * 0.36f;
            if (Math.abs(target[i] - drawn[i]) > 0.012f) animating = true;
            float x = padX + i * (barWidth + gap);
            float barHeight = dp(5) + (height - padY * 2 - dp(5)) * drawn[i];
            bounds.set(x, (height - barHeight) / 2f, x + barWidth, (height + barHeight) / 2f);
            int color = !listening ? Color.rgb(58, 78, 97)
                    : Color.rgb(43 + (int) (75 * drawn[i]),
                            126 + (int) (88 * drawn[i]),
                            170 + (int) (38 * drawn[i]));
            paint.setColor(color);
            canvas.drawRoundRect(bounds, dp(5), dp(5), paint);
        }
        if (animating) postInvalidateDelayed(42L);
    }

    private float dp(float d) {
        return d * getResources().getDisplayMetrics().density;
    }
}
