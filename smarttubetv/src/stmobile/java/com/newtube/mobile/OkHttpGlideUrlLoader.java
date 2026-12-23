package com.newtube.mobile;

import androidx.annotation.NonNull;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.HttpException;
import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.data.DataFetcher;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Glide {@link GlideUrl} loader backed by the app's OkHttp stack.
 *
 * <p>Glide's stock loader uses {@code HttpURLConnection}, which does not go
 * through {@code OkHttpFactory}: thumbnails and avatars would bypass the
 * Fake-SNI transport (DNS-over-HTTPS + decoy SNI) and fail on networks that
 * filter YouTube by SNI. This loader derives a client from the shared
 * (Fake-SNI aware) OkHttp client with the same 15 s connect/read budget as
 * {@link NewTubeGlideModule} configures for Glide.</p>
 */
public final class OkHttpGlideUrlLoader implements ModelLoader<GlideUrl, InputStream> {
    private static final int TIMEOUT_SECONDS = 15;

    @Override
    public LoadData<InputStream> buildLoadData(@NonNull GlideUrl model, int width, int height,
                                               @NonNull Options options) {
        return new LoadData<>(model, new OkHttpUrlFetcher(model));
    }

    @Override
    public boolean handles(@NonNull GlideUrl model) {
        return true;
    }

    public static final class Factory implements ModelLoaderFactory<GlideUrl, InputStream> {
        @NonNull
        @Override
        public ModelLoader<GlideUrl, InputStream> build(@NonNull MultiModelLoaderFactory multiFactory) {
            return new OkHttpGlideUrlLoader();
        }

        @Override
        public void teardown() {
        }
    }

    private static final class OkHttpUrlFetcher implements DataFetcher<InputStream> {
        private final GlideUrl mGlideUrl;
        private volatile Call mCall;
        private volatile Response mResponse;
        private volatile InputStream mStream;
        private volatile boolean mCancelled;

        OkHttpUrlFetcher(GlideUrl glideUrl) {
            mGlideUrl = glideUrl;
        }

        @Override
        public void loadData(@NonNull Priority priority,
                             @NonNull DataCallback<? super InputStream> callback) {
            try {
                Request.Builder request = new Request.Builder().url(mGlideUrl.toStringUrl());
                Map<String, String> headers = mGlideUrl.getHeaders();
                if (headers != null && !headers.isEmpty()) {
                    request.headers(Headers.of(headers));
                }
                Call call = client().newCall(request.build());
                mCall = call;
                if (mCancelled) {
                    call.cancel();
                    return;
                }
                Response response = call.execute();
                mResponse = response;
                if (!response.isSuccessful()) {
                    int code = response.code();
                    response.close();
                    throw new HttpException("Failed to load " + mGlideUrl + " code " + code, code);
                }
                ResponseBody body = response.body();
                if (body == null) {
                    throw new HttpException("Empty body for " + mGlideUrl);
                }
                InputStream stream = body.byteStream();
                mStream = stream;
                if (mCancelled) {
                    cleanup();
                    return;
                }
                callback.onDataReady(stream);
            } catch (IOException e) {
                callback.onLoadFailed(e);
            } catch (RuntimeException e) {
                callback.onLoadFailed(e);
            }
        }

        @Override
        public void cleanup() {
            closeQuietly(mStream);
            mStream = null;
            Response response = mResponse;
            mResponse = null;
            if (response != null) {
                response.close();
            }
            mCall = null;
        }

        @Override
        public void cancel() {
            mCancelled = true;
            Call call = mCall;
            if (call != null) {
                call.cancel();
            }
        }

        @NonNull
        @Override
        public Class<InputStream> getDataClass() {
            return InputStream.class;
        }

        @NonNull
        @Override
        public DataSource getDataSource() {
            return DataSource.REMOTE;
        }

        private static void closeQuietly(InputStream stream) {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** Lazily derives one Glide client per shared-client generation (same pool/config). */
    private static final class ClientHolder {
        private static OkHttpClient sBase;
        private static OkHttpClient sClient;

        static synchronized OkHttpClient get() {
            OkHttpClient base = OkHttpManager.instance().getStreamingClient();
            if (sClient == null || sBase != base) {
                sBase = base;
                // Derive from the shared client so Fake-SNI TLS/DNS/verifier, proxy and
                // interceptors are inherited; only the connect/read budget is Glide's.
                sClient = OkHttpFactory.derive(base)
                        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .callTimeout(0, TimeUnit.MILLISECONDS)
                        .build();
            }
            return sClient;
        }
    }

    private static OkHttpClient client() {
        return ClientHolder.get();
    }
}
