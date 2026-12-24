package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.SecureJson;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

@Keep
public class AccountsData implements AccountChangeListener {
    private static final String TAG = AccountsData.class.getSimpleName();
    private static final String SETTINGS_FILE = "accounts.json";
    private static final String SECTION = "passwords";
    @SuppressLint("StaticFieldLeak")
    private static AccountsData sInstance;
    private final File mFile;
    @Expose
    @SerializedName("selectAccountOnBoot")
    private boolean mIsSelectAccountOnBootEnabled;
    private boolean mIsPasswordAccepted;
    @Expose
    @SerializedName("passwords")
    private Map<String, PasswordItem> mPasswords = new HashMap<>();

    @Keep
    private static class PasswordItem {
        @Expose
        @SerializedName("accountName")
        public String accountName;
        @Expose
        @SerializedName("password")
        public String password;

        public PasswordItem() {
            // Gson
        }

        public PasswordItem(String accountName, String password) {
            this.accountName = accountName;
            this.password = password;
        }
    }

    private AccountsData(Context context) {
        mFile = StoragePaths.secureFile(context, SETTINGS_FILE);
        MediaServiceManager.instance().addAccountListener(this);
        restoreState();
    }

    public static AccountsData instance(Context context) {
        if (sInstance == null) {
            sInstance = new AccountsData(context.getApplicationContext());
        }

        return sInstance;
    }

    public void selectAccountOnBoot(boolean select) {
        mIsSelectAccountOnBootEnabled = select;
        persistState();
    }

    public boolean isSelectAccountOnBootEnabled() {
        return mIsSelectAccountOnBootEnabled;
    }

    public void setAccountPassword(String password) {
        mPasswords.put(getAccountName(), new PasswordItem(getAccountName(), password));

        persistState();
    }

    public String getAccountPassword() {
        if (getAccountName() == null) {
            return null;
        }

        PasswordItem passwordItem = mPasswords.get(getAccountName());

        return passwordItem != null ? passwordItem.password : null;
    }

    /** NEWTUBE(settings): whether any account has a password (the phone has no row for one). */
    public boolean hasAccountPasswords() {
        for (PasswordItem item : mPasswords.values()) {
            if (item.password != null) {
                return true;
            }
        }

        return false;
    }

    /** NEWTUBE(settings): every account's password at once. */
    public void clearAccountPasswords() {
        mPasswords.clear();

        persistState();
    }

    public boolean isPasswordAccepted() {
        return mIsPasswordAccepted || getAccountPassword() == null;
    }

    public void setPasswordAccepted(boolean accepted) {
        mIsPasswordAccepted = accepted;
    }

    public void persistNowSync() {
        persistState();
    }

    private void restoreState() {
        loadDefaults();

        try {
            SecureJson.readSectionInto(mFile, SECTION, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        if (mPasswords == null) {
            mPasswords = new HashMap<>();
        }
    }

    private void loadDefaults() {
        mIsSelectAccountOnBootEnabled = false;
        mPasswords = new HashMap<>();
    }

    private void persistState() {
        SecureJson.writeSection(mFile, SECTION, this);
    }

    private String getAccountName() {
        Account account = MediaServiceManager.instance().getSelectedAccount();
        return account != null ? account.getName() : null;
    }

    @Override
    public void onAccountChanged(Account account) {
        mIsPasswordAccepted = false;
    }
}
