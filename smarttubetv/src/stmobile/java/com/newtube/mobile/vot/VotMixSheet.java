package com.newtube.mobile.vot;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.liskovsoft.smartyoutubetv2.common.prefs.VotData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.MobileSheets;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * In-player voice translation sheet: auto-translate, volumes (original / translation), adaptive
 * ducking and the optional Yandex token entry. Every control writes {@link VotData} immediately
 * and notifies the controller, so the mix changes under the fingers.
 */
final class VotMixSheet {
    private VotMixSheet() {
    }

    static void show(@NonNull Activity activity, @Nullable Runnable onChanged) {
        VotData data = VotData.instance(activity);
        BottomSheetDialog sheet = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_mobile_sheet);
        root.setPadding(0, dp(activity, 8), 0, 0);

        View handle = new View(activity);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(activity, 8);
        handle.setLayoutParams(handleLp);
        handle.setBackgroundResource(R.drawable.bg_mobile_sheet_handle);
        root.addView(handle);

        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        root.addView(scroll);

        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, 0, 0, dp(activity, 16));
        scroll.addView(rows, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(activity);
        title.setText(R.string.mobile_player_voice_translate);
        title.setTextColor(color(activity, R.color.mobile_color_on_surface));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 12));
        rows.addView(title);

        addSwitch(activity, rows, R.string.vot_mix_auto, R.string.vot_mix_auto_desc,
                data.isAutoTranslateEnabled(), on -> {
                    data.setAutoTranslateEnabled(on);
                    notify(onChanged);
                });
        addSwitch(activity, rows, R.string.vot_mix_prefer_youtube_dub,
                R.string.vot_mix_prefer_youtube_dub_desc, data.isPreferYoutubeAutoDub(), on -> {
                    data.setPreferYoutubeAutoDub(on);
                    notify(onChanged);
                });
        addSlider(activity, rows, R.string.vot_mix_original_volume, 100, 5,
                data.getOriginalVolumePercent(), value -> {
                    data.setOriginalVolumePercent(value);
                    notify(onChanged);
                });
        addSlider(activity, rows, R.string.vot_mix_translation_volume,
                VotData.MAX_TRANSLATION_VOLUME_PERCENT, 5, data.getTranslationVolumePercent(), value -> {
                    data.setTranslationVolumePercent(value);
                    notify(onChanged);
                });
        addSwitch(activity, rows, R.string.vot_mix_adaptive_duck, R.string.vot_mix_adaptive_duck_desc,
                data.isAdaptiveDuckingEnabled(), on -> {
                    data.setAdaptiveDuckingEnabled(on);
                    notify(onChanged);
                });
        String accountSummary = data.getOAuthAccountName() != null
                ? activity.getString(R.string.vot_token_set_account, data.getOAuthAccountName())
                : data.hasOAuthToken()
                ? activity.getString(R.string.vot_token_set, data.getTokenPreview())
                : activity.getString(R.string.vot_token_not_set);
        addActionRow(activity, rows, R.string.vot_mix_account, accountSummary, () -> {
            sheet.dismiss();
            VotTokenDialog.show(activity, onChanged);
        });

        sheet.setContentView(root);
        sheet.show();
        try {
            @SuppressWarnings("rawtypes")
            BottomSheetBehavior behavior = sheet.getBehavior();
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            // The player may be landscape/immersive: keep the system bars hidden over the sheet.
            MobileSheets.keepSystemBarsHidden(sheet.getWindow());
        } catch (RuntimeException ignored) {
            // A collapsed-but-usable sheet is better than a crash on an unexpected theme.
        }
    }

    private static void notify(@Nullable Runnable onChanged) {
        if (onChanged != null) {
            onChanged.run();
        }
    }

    private static void addSwitch(Activity activity, LinearLayout parent, int titleRes, int descRes,
                                  boolean checked, Consumer<Boolean> onChange) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 16), dp(activity, 10));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        texts.setLayoutParams(textsLp);

        TextView title = new TextView(activity);
        title.setText(titleRes);
        title.setTextColor(color(activity, R.color.mobile_color_on_surface));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        texts.addView(title);

        TextView desc = new TextView(activity);
        desc.setText(descRes);
        desc.setTextColor(color(activity, R.color.mobile_color_on_surface_secondary));
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        texts.addView(desc);
        row.addView(texts);

        SwitchMaterial toggle = new SwitchMaterial(activity);
        toggle.setChecked(checked);
        toggle.setClickable(false);
        toggle.setFocusable(false);
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleLp.setMarginStart(dp(activity, 16));
        row.addView(toggle, toggleLp);

        row.setOnClickListener(v -> {
            boolean next = !toggle.isChecked();
            toggle.setChecked(next);
            onChange.accept(next);
        });
        parent.addView(row);
    }

    private static void addSlider(Activity activity, LinearLayout parent, int titleRes, int maxPercent,
                                  int stepPercent, int currentPercent, IntConsumer onChange) {
        LinearLayout block = new LinearLayout(activity);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 20), dp(activity, 6));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText(titleRes);
        title.setTextColor(color(activity, R.color.mobile_color_on_surface));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        TextView value = new TextView(activity);
        value.setTextColor(color(activity, R.color.mobile_color_on_surface_secondary));
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        header.addView(value);
        block.addView(header);

        SeekBar seekBar = new SeekBar(activity);
        int maxSteps = Math.max(1, maxPercent / stepPercent);
        seekBar.setMax(maxSteps);
        int progress = Math.max(0, Math.min(maxSteps, Math.round(currentPercent / (float) stepPercent)));
        seekBar.setProgress(progress);
        value.setText(activity.getString(R.string.vot_volume_percent, progress * stepPercent));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int percent = Math.max(0, Math.min(maxPercent, progress * stepPercent));
                value.setText(activity.getString(R.string.vot_volume_percent, percent));
                if (fromUser) {
                    onChange.accept(percent);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        block.addView(seekBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        parent.addView(block);
    }

    private static void addActionRow(Activity activity, LinearLayout parent, int titleRes,
                                     CharSequence summary, Runnable onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        TypedValue selectable = new TypedValue();
        if (activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true)
                && selectable.resourceId != 0) {
            row.setBackgroundResource(selectable.resourceId);
        }
        row.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 16), dp(activity, 12));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(activity);
        title.setText(titleRes);
        title.setTextColor(color(activity, R.color.mobile_color_on_surface));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        texts.addView(title);

        TextView summaryView = new TextView(activity);
        summaryView.setText(summary);
        summaryView.setTextColor(color(activity, R.color.mobile_color_on_surface_secondary));
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (TextUtils.isEmpty(summary)) {
            summaryView.setVisibility(View.GONE);
        }
        texts.addView(summaryView);
        row.addView(texts);

        ImageView arrow = new ImageView(activity);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(color(activity, R.color.mobile_color_on_surface_secondary));
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20));
        arrowLp.setMarginStart(dp(activity, 8));
        row.addView(arrow, arrowLp);

        row.setOnClickListener(v -> onClick.run());
        parent.addView(row);
    }

    private static int color(Activity activity, int colorRes) {
        return ContextCompat.getColor(activity, colorRes);
    }

    private static int dp(Activity activity, int value) {
        return VotTokenDialog.dp(activity, value);
    }
}
