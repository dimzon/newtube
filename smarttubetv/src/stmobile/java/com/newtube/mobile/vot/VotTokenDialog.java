package com.newtube.mobile.vot;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.VotData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.ThemeMode;

/**
 * Phone dialog for the optional Yandex OAuth token (live voices). The token is stored only in the
 * app's private preferences and never logged.
 */
public final class VotTokenDialog {
    private VotTokenDialog() {
    }

    public static void show(@NonNull Activity activity, @Nullable Runnable onChanged) {
        VotData data = VotData.instance(activity);
        int pad = dp(activity, 20);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, dp(activity, 8), pad, 0);

        TextView message = new TextView(activity);
        message.setText(R.string.vot_token_dialog_message);
        message.setTextSize(14);
        content.addView(message);

        // In-app Yandex sign-in (same OAuth client/flow VTube uses); manual token paste stays
        // below for users who already have a token from another VOT client.
        MaterialButton login = new MaterialButton(activity);
        login.setText(R.string.vot_yandex_login);
        login.setTextColor(ThemeMode.color(activity, R.attr.newtubeColorOnAccent));
        login.setBackgroundTintList(ColorStateList.valueOf(
                ThemeMode.color(activity, R.attr.newtubeColorAccent)));
        login.setAllCaps(false);
        LinearLayout.LayoutParams loginLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loginLp.topMargin = dp(activity, 12);
        content.addView(login, loginLp);

        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(R.string.vot_token_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setText(data.getOAuthToken());
        if (!TextUtils.isEmpty(input.getText())) {
            input.setSelection(input.length());
        }
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = dp(activity, 8);
        content.addView(input, inputLp);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.MobileAlertDialog)
                .setTitle(R.string.vot_token_dialog_title)
                .setView(content)
                .setPositiveButton(R.string.vot_token_save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.vot_token_clear, null)
                .create();
        dialog.show();

        login.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(VotYandexLoginActivity.intent(activity));
        });

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String token = input.getText() != null
                    ? input.getText().toString().trim().replaceAll("\\s+", "") : "";
            if (TextUtils.isEmpty(token)) {
                MessageHelpers.showMessage(activity, R.string.vot_token_empty);
                return;
            }
            data.setOAuthToken(token);
            MessageHelpers.showMessage(activity, R.string.vot_token_saved);
            if (onChanged != null) {
                onChanged.run();
            }
            dialog.dismiss();
        });

        if (data.hasOAuthToken()) {
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> {
                data.clearOAuthToken();
                MessageHelpers.showMessage(activity, R.string.vot_token_removed);
                if (onChanged != null) {
                    onChanged.run();
                }
                dialog.dismiss();
            });
        } else {
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setVisibility(View.GONE);
        }
    }

    static int dp(@NonNull Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
