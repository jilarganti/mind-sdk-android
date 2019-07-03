package com.mind.api.sdk;

import android.os.Build;
import okhttp3.Call;
import okhttp3.CipherSuite;
import okhttp3.ConnectionSpec;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.logging.HttpLoggingInterceptor;
import org.json.JSONObject;

import javax.annotation.concurrent.ThreadSafe;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@ThreadSafe
class ConferenceContext {

    static ConferenceContext create(String conferenceURI, String token) {
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY);
        OkHttpClient.Builder httpClientBuilder = new OkHttpClient.Builder().addInterceptor(chain -> chain.proceed(chain.request().newBuilder().addHeader("Authorization", "Bearer " + token).build())).addInterceptor(logging);
        // Android 7.0 Nougat (API level 23) supports only `secp256r1` curve for TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm (https://stackoverflow.com/q/39133437 for details). The curve is insecure and HTTP
        // gate of Mind API doesn't support it, that's why for Android Nougat we use TLS_DHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm which is slower but not less secure. Otherwise any HTTP connection would end up with
        // `SSLHandshakeException: Handshake failed`.
        if (Build.VERSION.SDK_INT == 24)
        {
            httpClientBuilder.connectionSpecs(Arrays.asList(new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).cipherSuites(CipherSuite.TLS_DHE_RSA_WITH_AES_256_GCM_SHA384).build(), ConnectionSpec.CLEARTEXT));
        }
        return new ConferenceContext(conferenceURI, Executors.newSingleThreadScheduledExecutor(), httpClientBuilder.build());
    }

    private final ThreadLocal<ConferenceContext> currentThreadContext = new ThreadLocal<>();

    private final String conferenceURI;
    private final ScheduledExecutorService executorService;
    private final OkHttpClient httpClient;

    private ConferenceContext(String conferenceURI, ScheduledExecutorService executorService, OkHttpClient httpClient) {
        this.conferenceURI = conferenceURI;
        this.executorService = executorService;
        this.httpClient = httpClient;
    }

    void prepare() {
        try {
            executorService.submit(() -> {
                currentThreadContext.set(this);
            }).get();
        } catch (Exception exception) {
            throw new RuntimeException("Can't prepare conference context:", exception);
        }
    }

    void destroy() {
        executorService.shutdown();
    }

    void execute(Runnable runnable) {
        if (currentThreadContext.get() == this) {
            runnable.run();
        } else {
            executorService.submit(runnable);
        }
    }

    ScheduledFuture<?> schedule(Runnable runnable, long delay, TimeUnit unit) {
        return executorService.schedule(runnable, delay, unit);
    }

    Call newGetCall(String relativeURI) {
        return httpClient.newCall(new Request.Builder().url(conferenceURI + relativeURI).build());
    }

    Call newPostCall(String relativeURI, JSONObject json) {
        return httpClient.newCall(new Request.Builder().url(conferenceURI + relativeURI).post(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), json.toString())).build());
    }

    WebSocket newWebSocket(WebSocketListener listener) {
        return httpClient.newWebSocket(new Request.Builder().url(conferenceURI).build(), listener);
    }

}
