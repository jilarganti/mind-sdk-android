package com.mind.api.sdk;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.AnyThread;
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
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@AnyThread
class ConferenceContext {

    private final ThreadLocal<ConferenceContext> currentThreadContext = new ThreadLocal<>();

    private final Looper listenerLooper = Looper.getMainLooper();
    private final String conferenceURI;
    private final ConferenceListener listener;

    private volatile ScheduledExecutorService executorService;
    private volatile OkHttpClient httpClient;

    ConferenceContext(String conferenceURI, ConferenceListener listener) {
        this.conferenceURI = conferenceURI;
        this.listener = listener;
    }

    String getApplicationId() {
        return conferenceURI.split("/")[3];

    }

    String getConferenceId() {
        return conferenceURI.split("/")[4];
    }

    synchronized void prepare(String token) {
        OkHttpClient.Builder httpClientBuilder = new OkHttpClient.Builder().addInterceptor(chain -> chain.proceed(chain.request().newBuilder().addHeader("Authorization", "Bearer " + token).build()));
        // Android 7.0 Nougat (API level 24) supports only `secp256r1` curve for TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm (see https://stackoverflow.com/q/39133437 for details). The curve is insecure and HTTP
        // gate of Mind API doesn't support it, that's why for Android Nougat we use TLS_DHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm which is slower but not less secure. Otherwise any HTTP connection would end up with
        // `SSLHandshakeException: Handshake failed`.
        if (Build.VERSION.SDK_INT == 24) {
            httpClientBuilder.connectionSpecs(Arrays.asList(new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).cipherSuites(CipherSuite.TLS_DHE_RSA_WITH_AES_256_GCM_SHA384).build(), ConnectionSpec.CLEARTEXT));
        }
        httpClient = httpClientBuilder.build();
        executorService = Executors.newSingleThreadScheduledExecutor();
        try {
            executorService.submit(() -> {
                currentThreadContext.set(this);
            }).get();
        } catch (Exception exception) {
            throw new RuntimeException("Can't prepare conference context:", exception);
        }
    }

    synchronized void destroy() {
        executorService.shutdown();
    }

    Future<?> execute(Runnable runnable) {
        if (currentThreadContext.get() == this) {
            try {
                runnable.run();
                return CompletableFuture.completedFuture(null);
            } catch (Exception exception) {
                return CompletableFuture.failedFuture(exception);
            }
        }
        synchronized (this) {
            if (executorService.isShutdown()) {
                return CompletableFuture.completedFuture(null);
            } else {
                return executorService.submit(runnable);
            }
        }
    }

    synchronized Future<?> schedule(Runnable runnable, long delay, TimeUnit unit) {
        if (executorService.isShutdown()) {
            return CompletableFuture.completedFuture(null);
        } else {
            return executorService.schedule(runnable, delay, unit);
        }
    }

    void executeOnMainThread(Runnable runnable) {
        new Handler(listenerLooper).post(runnable);
    }

    void scheduleOnMainThread(Runnable runnable, long delay, TimeUnit unit) {
        new Handler(listenerLooper).postDelayed(runnable, unit.toMillis(delay));
    }

    CompletableFuture<JSONObject> newHttpGet(String relativeURI) {
        return newHttpGet(relativeURI, null);
    }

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
                        result.complete(content.length() > 0 ? new JSONObject(content) : new JSONObject());
                    } else {
                        throw new IOException("Can't GET " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    result.completeExceptionally(exception);
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    result.completeExceptionally(exception);
                }
            }

        });
        return result;
    }

    CompletableFuture<JSONObject> newHttpPost(String relativeURI, JSONObject dto) {
        return newHttpPost(relativeURI, dto, null);
    }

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
                        result.complete(content.length() > 0 ? new JSONObject(content) : new JSONObject());
                    } else {
                        throw new IOException("Can't POST to " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    result.completeExceptionally(exception);
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    result.completeExceptionally(exception);
                }
            }

        });
        return result;
    }

    CompletableFuture<JSONObject> newHttpPatch(String relativeURI, JSONObject dto) {
        return newHttpPatch(relativeURI, dto, null);
    }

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
                        result.complete(content.length() > 0 ? new JSONObject(content) : new JSONObject());
                    } else {
                        throw new IOException("Can't PATCH " + conferenceURI + relativeURI + ": " + response.code());
                    }
                } catch (Exception exception) {
                    result.completeExceptionally(exception);
                }
            }

            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    result.completeExceptionally(exception);
                }
            }

        });
        return result;
    }

    WebSocket newWebSocket(WebSocketListener listener) {
        return httpClient.newWebSocket(new Request.Builder().url(conferenceURI).build(), listener);
    }

    void fireOnConferenceNameChanged(Conference conference) {
        executeOnMainThread(() -> listener.onConferenceNameChanged(conference.getName()));
    }

    void fireOnConferenceRecordingStarted(Conference conference) {
        executeOnMainThread(() -> listener.onConferenceRecordingStarted());
    }

    void fireOnConferenceRecordingStopped(Conference conference) {
        executeOnMainThread(() -> listener.onConferenceRecordingStopped());
    }

    void fireOnConferenceEnded(Conference conference) {
        executeOnMainThread(() -> listener.onConferenceEnded());
    }

    void fireOnParticipantJoined(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantJoined(participant));
    }

    void fireOnParticipantExited(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantExited(participant));
    }

    void fireOnParticipantExpelled(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantExpelled(participant));
    }

    void fireOnParticipantNameChanged(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantNameChanged(participant, participant.getName()));
    }

    void fireOnParticipantRoleChanged(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantRoleChanged(participant, participant.getRole()));
    }

    void fireOnParticipantLayoutChanged(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantLayoutChanged(participant, participant.getLayout()));
    }

    void fireOnParticipantMediaChanged(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantMediaChanged(participant, participant.isStreamingVideo(), participant.isStreamingAudio()));
    }

    void fireOnParticipantSecondaryMediaChanged(Participant participant) {
        executeOnMainThread(() -> listener.onParticipantSecondaryMediaChanged(participant, participant.isStreamingSecondaryVideo(), participant.isStreamingSecondaryAudio()));
    }

    void fireOnMessageReceived(Message message) {
        executeOnMainThread(() -> listener.onConferenceMessageReceived(message));
    }

}
