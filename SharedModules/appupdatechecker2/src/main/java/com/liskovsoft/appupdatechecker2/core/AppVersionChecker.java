package com.liskovsoft.appupdatechecker2.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager.NameNotFoundException;
import android.net.Uri;
import android.os.AsyncTask;

import com.liskovsoft.appupdatechecker2.other.downloadmanager.DownloadManager;
import com.liskovsoft.appupdatechecker2.other.downloadmanager.DownloadManager.MyRequest;
import com.liskovsoft.sharedutils.mylogger.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;

import com.liskovsoft.appupdatechecker2.utils.StreamUtils;

/**
 * NEWTUBE(update-api): reads GitHub's latest published release
 * ({@code GET /repos/dimzon/newtube/releases/latest}) and compares its tag version with the
 * installed app. The release's asset matching the device ABI (or the universal APK) is what
 * {@link #startUpgrade()} / the download flow fetches; the release body's "What's new" bullets
 * are the notes. The tag maps to versionCode in {@link UpdateManifest}.
 */
public class AppVersionChecker {
    private final static String TAG = AppVersionChecker.class.getSimpleName();
    private int mCurrentAppVersion;
    private Uri[] mDownloadUrls;
    private final Context mContext;
    private boolean mInProgress;
    private final AppVersionCheckerListener mListener;

    @SuppressWarnings("deprecation")
    public AppVersionChecker(Context context, AppVersionCheckerListener listener) {
        mContext = context;
        mListener = listener;

        try {
            mCurrentAppVersion = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
        } catch (final NameNotFoundException e) {
            String msg = "Cannot get version for self!";
            Log.e(TAG, msg);
            mListener.onCheckError(new IllegalStateException(msg));
        }
    }

    /**
     * Checks for updates immediately (manual "Check for updates").
     * @param versionListUrls URL array, tried in order; first valid answer is used
     */
    public void checkForUpdates(Uri[] versionListUrls) {
        Log.d(TAG, "Checking for updates...");

        if (mInProgress) {
            Log.e(TAG, "Another update is running. Cancelling...");
            return;
        }

        if (versionListUrls == null || versionListUrls.length == 0) {
            Log.w(TAG, "Supplied url update list is null or empty");
        } else if (mJsonUpdateTask == null) {
            mListener.processDownloadUrls(versionListUrls);

            mJsonUpdateTask = new GetVersionJsonTask();
            // NEWTUBE(update-flow): off the app-wide SERIAL executor - the user is watching
            // "Checking for updates...", and any AsyncTask queued ahead would hold it up.
            mJsonUpdateTask.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, versionListUrls);
        } else {
            // NEWTUBE(update-flow): the check already running answers the same listener. Reporting an
            // error here showed "Couldn't check" to a user who opened the update screen while the
            // launch check was still starting, and stamped the throttle clock as if one had failed.
            Log.d(TAG, "checkForUpdates() called while already checking for updates. Ignoring...");
        }
    }

    private void triggerFromJson(JSONObject jo) throws JSONException {
        // NEWTUBE(update-api): UpdateManifest parses the GitHub release object (pure Java,
        // unit-tested) and picks the APK for the device ABI (universal fallback).
        UpdateManifest manifest = UpdateManifest.parse(jo);

        final Uri[] downloadUrls = new Uri[manifest.downloadUrls.size()];

        for (int i = 0; i < downloadUrls.length; i++) {
            downloadUrls[i] = Uri.parse(manifest.downloadUrls.get(i));
        }

        mDownloadUrls = downloadUrls;
        mListener.processDownloadUrls(downloadUrls);

        if (mCurrentAppVersion >= manifest.latest().versionCode) {
            Log.d(TAG, "We're at (or past) the latest version (" + mCurrentAppVersion + ")");
        }

        mListener.onManifestReceived(manifest, downloadUrls);
    }

    private class VersionCheckException extends Exception {
        private static final long serialVersionUID = 397593559982487816L;

        public VersionCheckException(String msg) {
            super(msg);
        }
    }

    /**
     * Send off an intent to start the download of the app.
     */
    public void startUpgrade() {
        if (mDownloadUrls != null && mDownloadUrls.length > 0) {
            mContext.startActivity(new Intent(Intent.ACTION_VIEW, mDownloadUrls[0]));
        }
    }

    private GetVersionJsonTask mJsonUpdateTask;

    private class GetVersionJsonTask extends AsyncTask<Uri[], Integer, JSONObject> {
        private Exception mLastException;

        @Override
        protected void onProgressUpdate(Integer... values) {
            Log.d(TAG, "update check progress: " + values[0]);
            super.onProgressUpdate(values);
        }

        @Override
        protected JSONObject doInBackground(Uri[]... params) {
            mInProgress = true;
            publishProgress(0);

            final Uri[] urls = params[0];
            JSONObject jo = null;

            publishProgress(50);

            for (Uri url : urls) {
                jo = getJSON(url);
                if (jo != null)
                    break;
            }

            return jo;
        }

        private JSONObject getJSON(Uri urlStr) {
            JSONObject jo = null;
            try {
                DownloadManager manager = new DownloadManager(mContext);
                MyRequest request = new MyRequest(urlStr);
                request.setHeader("Accept", "application/vnd.github+json");
                request.setHeader("X-GitHub-Api-Version", "2022-11-28");
                long reqId = manager.enqueue(request);

                InputStream content = manager.getStreamForDownloadedFile(reqId);
                jo = new JSONObject(StreamUtils.inputStreamToString(content));
            } catch (final Exception ex) {
                // IllegalStateException | IllegalArgumentException | JSONException | SocketTimeoutException |
                // SocketException | StreamResetException | SSLException | ProtocolException
                Log.e(TAG, ex.getMessage(), ex);
                mLastException = ex;
            } finally {
                publishProgress(100);
            }

            return jo;
        }

        @Override
        protected void onPostExecute(JSONObject result) {
            // NEWTUBE(update-flow): idle before the listener runs - its answer can start the next
            // check ("Try again"), which used to be refused as "already checking".
            mInProgress = false;
            mJsonUpdateTask = null;

            if (result != null) {
                try {
                    triggerFromJson(result);
                } catch (final JSONException e) {
                    String msg = "Error parsing GitHub release JSON.";
                    Log.e(TAG, msg, e);
                    mListener.onCheckError(new IllegalStateException(msg, e));
                }
            } else {
                mListener.onCheckError(mLastException != null ? mLastException : new Exception("Unknown error. JSON content is null"));
            }
        }
    }

    public boolean isInProgress() {
        return mInProgress;
    }
}
