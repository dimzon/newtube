package com.newtube.mobile.ui.browse;

import android.app.Activity;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * NEWTUBE(page-title): Browse's top bar always names the current page (Home, Subscriptions, the
 * You tab, ...) instead of repeating the app name; a section opened from a You row (Channels,
 * Playlists, ...) is a sub-screen of You, so it also gets a back arrow like YouTube's sub-pages.
 */
final class BrowseTopBar {
    private static final float TITLE_SP = 20f;

    private final TextView mTitle;
    private final View mBack;
    private final int mPlainInset;
    private final int mBesideBackInset;

    BrowseTopBar(Activity activity, Runnable onBack) {
        mTitle = activity.findViewById(R.id.mobile_title_bar);
        mBack = activity.findViewById(R.id.mobile_title_back);
        mBack.setOnClickListener(v -> onBack.run());
        mPlainInset = mTitle.getPaddingStart();
        mBesideBackInset = activity.getResources()
                .getDimensionPixelSize(R.dimen.mobile_dialog_title_inset_with_back);
    }

    /**
     * Names the current page in {@code title} (the section name, or the You tab's name); the back
     * arrow is shown only for a sub-screen. Falls back to the app name if the section has no title.
     */
    void show(boolean subScreen, CharSequence title) {
        mBack.setVisibility(subScreen ? View.VISIBLE : View.GONE);
        mTitle.setText(title != null && title.length() > 0
                ? title : mTitle.getContext().getString(R.string.app_name));
        mTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP);
        mTitle.setPaddingRelative(subScreen ? mBesideBackInset : mPlainInset,
                mTitle.getPaddingTop(), mTitle.getPaddingEnd(), mTitle.getPaddingBottom());
    }
}
