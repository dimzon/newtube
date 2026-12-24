package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * NEWTUBE(accent): settings dialog to pick the accent hue. The slider spans the HSV hue circle;
 * saturation and value stay with {@link AccentPalette}, so the preview pill and the applied
 * overlay always keep readable on-accent text.
 */
public final class AccentPickerDialog {
    private AccentPickerDialog() {
    }

    public static void show(@NonNull Activity activity, @Nullable Runnable onChanged) {
        int pad = dp(activity, 20);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, dp(activity, 8), pad, 0);

        TextView hint = new TextView(activity);
        hint.setText(R.string.accent_picker_hint);
        hint.setTextColor(ContextCompat.getColor(activity, R.color.mobile_color_on_surface_secondary));
        hint.setTextSize(14);
        content.addView(hint);

        final int[] hue = {ThemeMode.getAccentHue()};
        HueSlider slider = new HueSlider(activity);
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 56));
        sliderLp.topMargin = dp(activity, 12);
        slider.setLayoutParams(sliderLp);
        slider.setContentDescription(activity.getString(R.string.mobile_settings_accent));
        content.addView(slider);

        MaterialButton preview = new MaterialButton(activity);
        preview.setText(R.string.accent_picker_preview);
        preview.setAllCaps(false);
        preview.setClickable(false);
        preview.setFocusable(false);
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewLp.topMargin = dp(activity, 8);
        preview.setLayoutParams(previewLp);
        content.addView(preview);

        Runnable updatePreview = () -> {
            AccentPalette palette = AccentPalette.of(hue[0], !ThemeMode.isLight(activity));
            preview.setTextColor(palette.onAccent);
            preview.setBackgroundTintList(ColorStateList.valueOf(palette.accent));
            slider.setThumbColor(palette.accent);
        };
        slider.setHue(hue[0]);
        slider.setOnHueChanged(value -> {
            hue[0] = AccentPalette.snapHue(value);
            updatePreview.run();
        });
        updatePreview.run();

        new MaterialAlertDialogBuilder(activity, R.style.MobileAlertDialog)
                .setTitle(R.string.mobile_settings_accent)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    ThemeMode.setAccentHue(activity, hue[0]);
                    if (onChanged != null) {
                        onChanged.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.accent_picker_reset, (dialog, which) -> {
                    ThemeMode.setAccentHue(activity, AccentPalette.DEFAULT_HUE);
                    if (onChanged != null) {
                        onChanged.run();
                    }
                })
                .show();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class HueSlider extends View {
        interface Listener {
            void onHueChanged(int hue);
        }

        private final Paint mBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mThumbStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mBarRect = new RectF();
        private final int mBarHeight;
        private final float mThumbRadius;
        private final int mStrokeWidth;
        private float mHue = AccentPalette.DEFAULT_HUE;
        private int mThumbColor = 0xFF9B46B8;
        @Nullable
        private Listener mListener;

        HueSlider(Context context) {
            super(context);
            mBarHeight = dp(context, 12);
            mThumbRadius = dp(context, 12);
            mStrokeWidth = dp(context, 4);
            mThumbPaint.setColor(Color.WHITE);
            mThumbStrokePaint.setStyle(Paint.Style.STROKE);
            mThumbStrokePaint.setStrokeWidth(mStrokeWidth);
            setFocusable(true);
            setClickable(true);
        }

        void setOnHueChanged(@Nullable Listener listener) {
            mListener = listener;
        }

        void setHue(int hue) {
            mHue = Math.max(0, Math.min(359, hue));
            invalidate();
        }

        void setThumbColor(int color) {
            mThumbColor = color;
            mThumbStrokePaint.setColor(color);
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = resolveSize(dp(getContext(), 280), widthMeasureSpec);
            int height = resolveSize(dp(getContext(), 56), heightMeasureSpec);
            setMeasuredDimension(width, height);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            float side = mThumbRadius + dp(getContext(), 2);
            float top = h / 2f - mBarHeight / 2f;
            mBarRect.set(side, top, w - side, top + mBarHeight);
            if (mBarRect.width() > 1f) {
                int[] colors = new int[25];
                for (int i = 0; i < colors.length; i++) {
                    colors[i] = Color.HSVToColor(new float[] {(i * 15) % 360, 0.85f, 0.95f});
                }
                mBarPaint.setShader(new LinearGradient(mBarRect.left, 0f, mBarRect.right, 0f,
                        colors, null, Shader.TileMode.CLAMP));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawRoundRect(mBarRect, mBarHeight / 2f, mBarHeight / 2f, mBarPaint);
            float cx = mBarRect.left + (mHue / 359f) * mBarRect.width();
            float cy = mBarRect.centerY();
            canvas.drawCircle(cx, cy, mThumbRadius, mThumbPaint);
            canvas.drawCircle(cx, cy, mThumbRadius, mThumbStrokePaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (action == MotionEvent.ACTION_DOWN && getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (mBarRect.width() > 0f) {
                    float fraction = (event.getX() - mBarRect.left) / mBarRect.width();
                    mHue = Math.max(0f, Math.min(1f, fraction)) * 359f;
                    if (mListener != null) {
                        mListener.onHueChanged(Math.round(mHue));
                    }
                    invalidate();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                performClick();
                return true;
            }
            return action == MotionEvent.ACTION_CANCEL || super.onTouchEvent(event);
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }
}
