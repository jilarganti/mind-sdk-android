package com.mind.api.sdk;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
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
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

class ConferenceSession {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: `mainLooperHandler` can be accessed on any thread
    private final Handler mainLooperHandler = new Handler(Looper.getMainLooper());

    private final String uri;
    private final String token;
    private final ConferenceListener listener;

    private OkHttpClient httpClient;
    private boolean destroyed;

    private ConferenceWebSocket ws;
    private int recoveryDelay;
    private Future<?> recoveryFuture;

    private Conference conference;

    private final List<String> notifications;

    @MainThread
    ConferenceSession(String uri, String token, ConferenceListener listener) {
        this.uri = uri.replaceFirst("/+$", "");
        this.token = token;
        this.listener = listener;
        this.destroyed = true;
        this.notifications = new LinkedList<>();
    }

    @MainThread
    String getApplicationId() {
        return uri.split("/")[3];

    }

    @MainThread
    String getConferenceId() {
        return uri.split("/")[4];
    }

    @MainThread
    String getRecordingURL() {
        return uri + "/recording?access_token=" + token;
    }

    @MainThread
    CompletableFuture<Conference> open() {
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
        final CompletableFuture<Conference> result = new CompletableFuture<>();
        final AtomicBoolean joined = new AtomicBoolean();
        Consumer<Throwable> recover = (exception) -> {
            if (joined.get()) {
                Log.w(LOGGER_TAG, "Conference session will be reopened in " + recoveryDelay + " seconds after a failure", exception);
                notifications.clear();
                recoveryFuture = scheduleOnMainThread(() -> ws.open(), recoveryDelay, TimeUnit.SECONDS);
                recoveryDelay = Math.min(recoveryDelay + 1, 10);
            } else {
                result.completeExceptionally(exception);
            }
        };
        ws = new ConferenceWebSocket(this) {

            @Override
            public void onOpened() {
                Log.d(LOGGER_TAG, "Conference session opened");
                newHttpGet("/?detailed=true").thenAccept((responseDTO) -> {
                    try {
                        if (conference == null) {
                            conference = Conference.fromDTO(ConferenceSession.this, responseDTO);
                        } else {
                            updateEntireModel(responseDTO);
                        }
                        recoveryDelay = 0;
                        if (!joined.get()) {
                            joined.set(true);
                            result.complete(conference);
                            processNotifications();
                        }
                    } catch (Exception exception) {
                        recover.accept(exception);
                    }
                }).exceptionally((exception) -> {
                    recover.accept(exception);
                    return null;
                });
            }

            @Override
            public void onMessageReceived(String notification) {
                notifications.add(notification);
                if (joined.get()) {
                    processNotifications();
                }
            }

            @Override
            public void onStagnated() {
                Log.w(LOGGER_TAG, "Conference session stagnated");
            }

            @Override
            public void onRecovered() {
                Log.w(LOGGER_TAG, "Conference session recovered");
            }

            @Override
            public void onClosed(int code) {
                switch (code) {
                    case 4000:
                        notifications.add("{\"type\":\"deleted\",\"location\":\"/\"}");
                        if (joined.get()) {
                            processNotifications();
                        }
                        break;
                    case 4001:
                        notifications.add("{\"type\":\"deleted\",\"location\":\"/participants/me\"}"); // FIXME: We have to use `me` alias here because we can be expelled from the conference before joining is completed (i.e. before the actual ID of `me` is known)
                        if (joined.get()) {
                            processNotifications();
                        }
                        break;
                    default:
                        recover.accept(new IOException("WebSocket closed: " + code));
                }
            }

        };
        ws.open();
        return result;
    }

    @MainThread
    void close() {
        if (recoveryFuture != null) {
            recoveryFuture.cancel(false);
            recoveryFuture = null;
        }
        if (conference != null) {
            conference.destroy();
            conference = null;
        }
        if (ws != null) {
            ws.close();
            ws = null;
        }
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
        final Call call = httpClient.newCall(new Request.Builder().url(uri + relativeURI).build());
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
                        throw new IOException("Can't GET " + uri + relativeURI + ": " + response.code());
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
        final Call call = httpClient.newCall(new Request.Builder().url(uri + relativeURI).post(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), dto.toString())).build());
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
                        throw new IOException("Can't POST to " + uri + relativeURI + ": " + response.code());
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
        final Call call = httpClient.newCall(new Request.Builder().url(uri + relativeURI).patch(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), dto.toString())).build());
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
                        throw new IOException("Can't PATCH " + uri + relativeURI + ": " + response.code());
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
        return httpClient.newWebSocket(new Request.Builder().url(uri).build(), listener);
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
    void fireOnParticipantPriorityChanged(Participant participant) {
        listener.onParticipantPriorityChanged(participant);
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
    void fireOnMePriorityChanged(Me me) {
        listener.onMePriorityChanged(me);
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

    private void updateEntireModel(JSONObject dto) throws JSONException {
        updateModelItem("/", dto);
        JSONArray participantDTOs = dto.getJSONArray("participants");
        // Build a set of IDs of online participants
        Set<String> onlineParticipantIDs = new HashSet<>();
        for (int i = 0; i < participantDTOs.length(); i++) {
            JSONObject participantDTO = participantDTOs.getJSONObject(i);
            if (participantDTO.getBoolean("online")) {
                onlineParticipantIDs.add(participantDTO.getString("id"));
            }
        }
        // Remove missing and offline participants
        List<Participant> participants = conference.getParticipants();
        for (int i = participants.size() - 1; i >= 0; i--) {
            if (!onlineParticipantIDs.contains(participants.get(i).getId())) {
                deleteModelItem("/participants/" + participants.get(i).getId());
            }
        }
        // Update existent participants and add new participants
        for (int i = 0; i < participantDTOs.length(); i++) {
            JSONObject participantDTO = participantDTOs.getJSONObject(i);
            if (participantDTO.getBoolean("online")) {
                Participant participant = conference.getParticipantById(participantDTO.getString("id"));
                if (participant != null) {
                    updateModelItem("/participants/" + participantDTO.getString("id"), participantDTO);
                } else {
                    createModelItem("/participants/" + participantDTO.getString("id"), participantDTO);
                }
            }
        }
    }

    private void createModelItem(String location, JSONObject dto) throws JSONException {
        if (location.startsWith("/participants/")) {
            if (dto.getBoolean("online")) {
                Participant participant = Participant.fromDTO(this, dto);
                conference.addParticipant(participant);
            }
        } else if (location.startsWith("/messages/")) {
            String sentBy = dto.getString("sentBy");
            if (Objects.equals(sentBy, getApplicationId())) {
                fireOnMeReceivedMessageFromApplication(conference.getMe(), dto.getString("text"));
            } else {
                fireOnMeReceivedMessageFromParticipant(conference.getMe(), dto.getString("text"), conference.getParticipantById(sentBy));
            }
        }
    }

    private void updateModelItem(String location, JSONObject dto) throws JSONException {
        if (location.equals("/")) {
            conference.update(dto);
        } else if (location.startsWith("/participants/")) {
            if (dto.getBoolean("online")) {
                Participant participant = conference.getParticipantById(location.substring("/participants/".length()));
                if (participant != null) {
                    participant.update(dto);
                } else {
                    createModelItem(location, dto);
                }
            } else {
                deleteModelItem(location);
            }
        }
    }

    private void deleteModelItem(String location) {
        if (location.equals("/")) {
            Conference conference = this.conference;
            MindSDK.exit(conference);
            fireOnConferenceEnded(conference);
        } else if (location.startsWith("/participants/me")) { // FIXME: We have to use `me` alias here because we can be expelled from the conference before joining is completed (i.e. before the actual ID of `me` is known)
            Conference conference = this.conference;
            MindSDK.exit(conference);
            fireOnMeExpelled(conference.getMe());
        } else if (location.startsWith("/participants/")) {
            Participant participant = conference.getParticipantById(location.substring("/participants/".length()));
            if (participant != null) {
                conference.removeParticipant(participant);
            }
        }
    }

    private void processNotifications() {
        for (String notification : notifications) {
            try {
                JSONObject json = new JSONObject(notification);
                switch (json.getString("type")) {
                    case "created":
                        createModelItem(json.getString("location"), json.getJSONObject("resource"));
                        break;
                    case "updated":
                        updateModelItem(json.getString("location"), json.getJSONObject("resource"));
                        break;
                    case "deleted":
                        deleteModelItem(json.getString("location"));
                        break;
                }
            } catch (JSONException exception) {
                Log.w(LOGGER_TAG, "Can't parse notification `" + notification + "`", exception);
            }
        }
        notifications.clear();
    }

}
