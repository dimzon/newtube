package com.liskovsoft.smartyoutubetv2.common.prefs.common;

import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Keep
public abstract class DataSaverBase extends DataChangeBase {
    private static final String TAG = DataSaverBase.class.getSimpleName();
    private final boolean mPersistImmediately;
    private final File mFile;
    @Expose
    @SerializedName("schema")
    private int mSchema = 1;
    @Expose
    @SerializedName("values")
    private List<Object> mValues;
    private final Runnable mPersistStateInt = this::persistStateInt;

    private interface Converter {
        Object convert(String input);
    }

    public DataSaverBase(Context context) {
        this(context, false);
    }

    public DataSaverBase(Context context, boolean persistImmediately) {
        mPersistImmediately = persistImmediately;
        mFile = StoragePaths.settingsFile(context, getSettingsFileName());
        mValues = new ArrayList<>();
        restoreState();
    }

    protected String getSettingsFileName() {
        return getClass().getSimpleName().toLowerCase(Locale.US) + ".json";
    }

    protected boolean getBoolean(int index) {
        return getBoolean(index, false);
    }

    protected boolean getBoolean(int index, boolean defaultValue) {
        return getValue(index, defaultValue, Helpers::parseBoolean);
    }

    protected void setBoolean(int index, boolean value) {
        setValue(index, value);
    }

    protected int getInt(int index) {
        return getInt(index, -1);
    }

    protected int getInt(int index, int defaultValue) {
        return getValue(index, defaultValue, Helpers::parseInt);
    }

    protected void setInt(int index, int value) {
        setValue(index, value);
    }

    @SuppressWarnings("unchecked")
    private <T> T getValue(int index, T defaultValue, Converter converter) {
        if (index >= mValues.size() || mValues.get(index) == null) {
            return defaultValue;
        }

        Object rawValue = mValues.get(index);
        if (rawValue instanceof String) {
            Object value = converter.convert((String) rawValue);
            mValues.set(index, value);
            return (T) value;
        } else if (defaultValue instanceof Integer && rawValue instanceof Number) {
            return (T) Integer.valueOf(((Number) rawValue).intValue());
        } else {
            return (T) rawValue;
        }
    }

    private <T> void setValue(int index, T value) {
        checkCapacity(index);
        mValues.set(index, value);
        persistState();
    }

    private void checkCapacity(int index) {
        int size = mValues.size();
        if (size <= index) { // fill with nulls
            for (int i = size; i <= index; i++) {
                mValues.add(null);
            }
        }
    }

    private void restoreState() {
        mValues = new ArrayList<>();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            mValues = new ArrayList<>();
        }

        if (mValues == null) {
            mValues = new ArrayList<>();
        }
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    public void persistNowSync() {
        persistStateInt();
    }

    private void persistState() {
        onDataChange();

        if (mPersistImmediately) {
            Utils.post(mPersistStateInt);
        } else {
            Utils.postDelayed(mPersistStateInt, 10_000);
        }
    }

    private void persistStateInt() {
        JsonStore.writeJson(mFile, this);
    }
}
