package com.mind.api.sdk;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.AnyThread;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.CipherSuite;
import okhttp3.ConnectionSpec;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

class ConferenceContext {

    // Thread-Safety: immutable references to thread-safe objects
    private final Handler mainLooperHandler = new Handler(Looper.getMainLooper());
    private final String conferenceURI;
    private final ConferenceListener listener;

    // Thread-Safety: accessed on the main thread only
    private volatile OkHttpClient httpClient;
    private boolean destroyed;

    @MainThread
    ConferenceContext(String conferenceURI, ConferenceListener listener) {
        this.conferenceURI = conferenceURI;
        this.listener = listener;
        this.destroyed = true;
    }

    @MainThread
    String getApplicationId() {
        return conferenceURI.split("/")[3];

    }

    @MainThread
    String getConferenceId() {
        return conferenceURI.split("/")[4];
    }

    @MainThread
    void prepare(String token) {
        OkHttpClient.Builder httpClientBuilder = new OkHttpClient.Builder().addInterceptor(chain -> chain.proceed(chain.request().newBuilder().addHeader("Authorization", "Bearer " + token).addHeader("Mind-SDK", "Mind Android SDK " + BuildConfig.VERSION_NAME).addHeader("User-Agent", "Android " + Build.VERSION.SDK_INT).build()));
        // Android 7.0 Nougat (API level 24) supports only `secp256r1` curve for TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm (see https://stackoverflow.com/q/39133437 for details). The curve is insecure and HTTP
        // gate of Mind API doesn't support it, that's why for Android Nougat we use TLS_DHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm which is slower but not less secure. Otherwise any HTTP connection would end up with
        // `SSLHandshakeException: Handshake failed`.
        if (Build.VERSION.SDK_INT == 24) {
            httpClientBuilder.connectionSpecs(Arrays.asList(new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).cipherSuites(CipherSuite.TLS_DHE_RSA_WITH_AES_256_GCM_SHA384).build(), ConnectionSpec.CLEARTEXT));
        }
        httpClient = httpClientBuilder.build();
        destroyed = false;
    }

    @MainThread
    void destroy() {
        destroyed = true;
    }

    @AnyThread
    void executeOnMainThread(Runnable runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (!destroyed) {
                runnable.run();
            }
        } else {
            mainLooperHandler.post(() -> {
                if (!destroyed) {
                    runnable.run();
                }
            });
        }
    }

    @MainThread
    Future<?> scheduleOnMainThread(Runnable runnable, long delay, TimeUnit unit) {
        final AtomicReference<Runnable> runnableReference = new AtomicReference<>();
        final CompletableFuture<Void> result = new CompletableFuture<Void>() {

            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                mainLooperHandler.removeCallbacks(runnableReference.get());
                return true;
            }

        };
        runnableReference.set(() -> {
            try {
                if (!destroyed) {
                    runnable.run();
                }
                result.complete(null);
            } catch (Exception exception) {
                result.completeExceptionally(exception);
            }
        });
        mainLooperHandler.postDelayed(runnableReference.get(), unit.toMillis(delay));
        return result;
    }

    @MainThread
    Future<?> scheduleOnMainThreadWithFixedDelay(Runnable runnable, long delay, TimeUnit unit) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        final AtomicReference<Runnable> runnableReference = new AtomicReference<>();
        runnableReference.set(() -> {
            try {
                if (!destroyed && !result.isCancelled()) {
                    runnable.run();
                    mainLooperHandler.postDelayed(runnableReference.get(), unit.toMillis(delay));
                }
            } catch (Exception exception) {
                result.completeExceptionally(exception);
            }
        });
        mainLooperHandler.postDelayed(runnableReference.get(), unit.toMillis(delay));
        return result;
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpGet(String relativeURI) {
        return newHttpGet(relativeURI, null);
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpGet(String relativeURI, Consumer<Call> cancellation) {
        final Call call = httpClient.newCall(new Request.Builder().url(conferenceURI + relativeURI).build());
        final CompletableFuture<JSONObject> result = new CompletableFuture<>();
        if (cancellation != null) {
            cancellation.accept(call);
        }
        call.enqueue(new Callback() {

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful()) {
                        String content = body.string().trim();
                        JSONObject responseDTO = content.length() > 0 ? new JSONObject(content) : new JSONObject();
                        executeOnMainThread(() -> {
                            result.complete(responseDTO);
                        });
                    } else {
                        throw new IOException("Can't GET " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

        });
        return result;
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpPost(String relativeURI, JSONObject dto) {
        return newHttpPost(relativeURI, dto, null);
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpPost(String relativeURI, JSONObject dto, Consumer<Call> cancellation) {
        final Call call = httpClient.newCall(new Request.Builder().url(conferenceURI + relativeURI).post(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), dto.toString())).build());
        final CompletableFuture<JSONObject> result = new CompletableFuture<>();
        if (cancellation != null) {
            cancellation.accept(call);
        }
        call.enqueue(new Callback() {

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful()) {
                        String content = body.string().trim();
                        JSONObject responseDTO = content.length() > 0 ? new JSONObject(content) : new JSONObject();
                        executeOnMainThread(() -> {
                            result.complete(responseDTO);
                        });
                    } else {
                        throw new IOException("Can't POST to " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

        });
        return result;
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpPatch(String relativeURI, JSONObject dto) {
        return newHttpPatch(relativeURI, dto, null);
    }

    @MainThread
    CompletableFuture<JSONObject> newHttpPatch(String relativeURI, JSONObject dto, Consumer<Call> cancellation) {
        final Call call = httpClient.newCall(new Request.Builder().url(conferenceURI + relativeURI).patch(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), dto.toString())).build());
        final CompletableFuture<JSONObject> result = new CompletableFuture<>();
        if (cancellation != null) {
            cancellation.accept(call);
        }
        call.enqueue(new Callback() {

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful()) {
                        String content = body.string().trim();
                        JSONObject responseDTO = content.length() > 0 ? new JSONObject(content) : new JSONObject();
                        executeOnMainThread(() -> {
                            result.complete(responseDTO);
                        });
                    } else {
                        throw new IOException("Can't PATCH " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    executeOnMainThread(() -> {
                        result.completeExceptionally(exception);
                    });
                }
            }

        });
        return result;
    }

    @MainThread
    WebSocket newWebSocket(WebSocketListener listener) {
        return httpClient.newWebSocket(new Request.Builder().url(conferenceURI).build(), listener);
    }

    @MainThread
    void fireOnConferenceNameChanged(Conference conference) {
        listener.onConferenceNameChanged(conference);
    }

    @MainThread
    void fireOnConferenceRecordingStarted(Conference conference) {
        listener.onConferenceRecordingStarted(conference);
    }

    @MainThread
    void fireOnConferenceRecordingStopped(Conference conference) {
        listener.onConferenceRecordingStopped(conference);
    }

    @MainThread
    void fireOnConferenceEnded(Conference conference) {
        listener.onConferenceEnded(conference);
    }

    @MainThread
    void fireOnParticipantJoined(Participant participant) {
        listener.onParticipantJoined(participant);
    }

    @MainThread
    void fireOnParticipantExited(Participant participant) {
        listener.onParticipantExited(participant);
    }

    @MainThread
    void fireOnParticipantNameChanged(Participant participant) {
        listener.onParticipantNameChanged(participant);
    }

    @MainThread
    void fireOnParticipantRoleChanged(Participant participant) {
        listener.onParticipantRoleChanged(participant);
    }

    @MainThread
    void fireOnParticipantLayoutChanged(Participant participant) {
        listener.onParticipantLayoutChanged(participant);
    }

    @MainThread
    void fireOnParticipantMediaChanged(Participant participant) {
        listener.onParticipantMediaChanged(participant);
    }

    @MainThread
    void fireOnParticipantSecondaryMediaChanged(Participant participant) {
        listener.onParticipantSecondaryMediaChanged(participant);
    }

    @MainThread
    void fireOnMeExpelled(Me me) {
        listener.onMeExpelled(me);
    }

    @MainThread
    void fireOnMeNameChanged(Me me) {
        listener.onMeNameChanged(me);
    }

    @MainThread
    void fireOnMeRoleChanged(Me me) {
        listener.onMeRoleChanged(me);
    }

    @MainThread
    void fireOnMeLayoutChanged(Me me) {
        listener.onMeLayoutChanged(me);
    }

    @MainThread
    void fireOnMeReceivedMessageFromApplication(Me me, String message) {
        listener.onMeReceivedMessageFromApplication(me, message);
    }

    @MainThread
    void fireOnMeReceivedMessageFromParticipant(Me me, String message, Participant participant) {
        listener.onMeReceivedMessageFromParticipant(me, message, participant);
    }

}
