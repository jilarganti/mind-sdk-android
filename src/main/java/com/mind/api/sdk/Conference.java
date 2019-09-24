package com.mind.api.sdk;

import android.support.annotation.MainThread;
import android.util.Log;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Function;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Response;

/**
 * Conference is a virtual space where participants can communicate to each other in real-time using audio, video and
 * text. {@link Conference} class represents an existent conference from point of view of {@link Me local participant}.
 * To instantiate {@link Conference} we need an URL of the conference and optionally {@link ConferenceListener} which
 * will be notified about all the changes in the conference:
 *
 * <pre>
 *     String conferenceURI = "https://api.mind.com/<APPLICATION_ID>/<CONFERENCE_ID>";
 *     ConferenceListener conferenceListener = new ConferenceListener() {
 *
 *        {@literal @}Override
 *         public void onParticipantJoined(Participant participant) {
 *             System.out.println(participant.getName() + " has joined the conference");
 *         }
 *
 *        {@literal @}Override
 *         public void onParticipantExited(Participant participant) {
 *             System.out.println(participant.getName() + " has exited the conference");
 *         }
 *
 *         ...
 *
 *     } ;
 *     Conference conference = new Conference(conferenceURI, conferenceListener);
 * </pre>
 *
 * The newly instantiated {@link Conference} object isn't fully operational till we complete {@link
 * Conference#join(String) joining} and after we perform {@link Conference#exit() exiting}. Once {@link Conference} is
 * fully operational it can be used for getting and setting parameters of the conference itself and participants, for
 * starting and stopping recording, and for getting conference media stream:
 *
 * <pre>
 *     // The `conference` isn't fully operational till we join it
 *     conference.join(participantToken).thenAccept((me) -> runOnUiThread(() -> {
 *         Video primaryVideo = findViewById(R.id.primaryVideo);
 *         MediaStream primaryStream = conference.getMediaStream(StreamingMode.VIDEO_AND_AUDIO);
 *         primaryVideo.setMediaStream(primaryStream);
 *     }));
 *     ...
 *
 *     conference.exit();
 *     // The `conference` isn't fully operational after we left it
 * });
 * </pre>
 */
@MainThread
public class Conference {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: immutable references to thread-safe objects
    private final String uri;
    private final String id;
    private final ConferenceListener listener;
    private final ConferenceContext context; // We "prepare" and "release" context on the main thread only
    private final WebRtcSubscription subscription;

    // Thread-Safety: accessed only on the context thread
    private ConferenceWebSocket ws;
    private int recoveryDelay;
    private Future<?> recoveryFuture;

    // Thread-Safety: accessed only on the main thread
    private String name;
    private ConferenceProfile profile;
    private Me me;
    private final List<Participant> participants;
    private final List<Message> messages;
    private final Map<String, Object> index;
    private String recordingURL;
    private boolean recordingStarted;
    private ConferenceLayout layout;

    /**
     * Creates and returns Conference object that represents the conference with a given URL. The second
     * argument used for registering a conference listener which will notify local participant about all the
     * actions of the remote participants. The created object isn't operational till local participant {@link
     * Conference#join joined} conference.
     *
     * @param uri The URI of the conference
     * @param listener The conference listener to get notifications about the actions of remote participants
     */
    public Conference(String uri, ConferenceListener listener) {
        this.uri = uri.replaceFirst("/+$", "");
        this.id = this.uri.replaceFirst("^.+/", "");
        this.listener = listener;
        this.profile = null;
        this.name = null;
        this.participants = new ArrayList<>();
        this.messages = new ArrayList<>();
        this.index = new HashMap<>();
        context = new ConferenceContext(this.uri);
        subscription = new WebRtcSubscription("/media", context);
    }

    /**
     * Joins the conference on behalf of a participant with a given token. The joining is asynchronous operation which
     * assumes establishing a WebSocket connection with the server and loading the current conference state. The method
     * returns a {@link CompletableFuture} that either resolves to a {@link Me} (if joining succeed) or throws an
     * exception (if joining failed). Any failure of the WebSocket connection that happened after the {@link
     * CompletableFuture} had been resolved, would be recovered automatically, so that the {@link Me} will stay online
     * till we {@link Conference#exit() exit} the conference.
     *
     * @param token The token of the participant on behalf of whom we are joining the conference.
     * @return The {@link CompletableFuture} that resolves to {@link Me}.
     */
    public CompletableFuture<Me> join(String token) {
        final CompletableFuture<Me> result = new CompletableFuture<>();
        recordingURL = this.uri + "/recording?access_token=" + token;
        context.prepare(token);
        context.execute(() -> {
            final AtomicBoolean joined = new AtomicBoolean();
            Function<Exception, Void> recover = (exception) -> {
                context.execute(() -> {
                    if (joined.get()) {
                        Log.w(LOGGER_TAG, "Participant session will be reopened in " + recoveryDelay + " seconds after a failure", exception);
                        recoveryFuture = context.schedule(() -> ws.open(), recoveryDelay, TimeUnit.SECONDS);
                        recoveryDelay = Math.min(recoveryDelay + 1, 10);
                    } else {
                        result.completeExceptionally(exception);
                    }
                });
                return null;
            };
            ws = new ConferenceWebSocket(context) {

                @Override
                public void onOpened() {
                    context.execute(() -> {
                        Log.d(LOGGER_TAG, "Participant session opened");
                        context.newGetCall("/?detailed=true").enqueue(new Callback() {

                            @Override
                            public void onResponse(Call call, Response response) {
                                context.executeOnMainThread(() -> {
                                    try (ResponseBody body = response.body()) {
                                        if (response.isSuccessful()) {
                                            JSONObject json = new JSONObject(body.string());
                                            if (me == null) {
                                                me = Me.fromJSON(context, json.getJSONArray("participants").getJSONObject(0));
                                                index.put("/participants/" + me.getId(), me);
                                                updateEntireModel(json, false);
                                            } else {
                                                updateEntireModel(json, true);
                                            }
                                            context.execute(() -> {
                                                recoveryDelay = 0;
                                                if (!joined.get()) {
                                                    joined.set(true);
                                                    result.complete(me);
                                                }
                                            });
                                        } else {
                                            throw new IOException("Can't get conference: " + response.code());
                                        }
                                    }
                                    catch (Exception exception) {
                                        recover.apply(exception);
                                    }
                                });
                            }

                            @Override
                            public void onFailure(Call call, IOException exception) {
                                context.execute(() -> {
                                    recover.apply(exception);
                                });
                            }

                        });
                    });
                }

                @Override
                public void onMessageReceived(String message) {
                    context.executeOnMainThread(() -> {
                        try {
                            JSONObject notification = new JSONObject(message);
                            switch (notification.getString("type")) {
                                case "created":
                                    createModelItem(notification.getString("location"), notification.getJSONObject("resource"), true);
                                    break;
                                case "updated":
                                    updateModelItem(notification.getString("location"), notification.getJSONObject("resource"), true);
                                    break;
                                case "deleted":
                                    deleteModelItem(notification.getString("location"), true);
                                    break;
                            }
                        }
                        catch (JSONException exception) {
                            recover.apply(exception);
                        }
                    });
                }

                @Override
                public void onStagnated() {
                    context.execute(() -> {
                        Log.w(LOGGER_TAG, "Participant session stagnated");
                    });
                }

                @Override
                public void onRecovered() {
                    context.execute(() -> {
                        Log.w(LOGGER_TAG, "Participant session recovered");
                    });
                }

                @Override
                public void onClosed(int code) {
                    context.execute(() -> {
                        switch (code) {
                            case 4000:
                                context.executeOnMainThread(() -> {
                                    listener.onConferenceEnded();
                                    exit();
                                });
                                break;
                            case 4001:
                                context.executeOnMainThread(() -> {
                                    listener.onParticipantExpelled(me);
                                    exit();
                                });
                                break;
                            default:
                                recover.apply(new IOException("WebSocket closed: " + code));
                        }
                    });
                }

            };
            ws.open();
        });
        return result;
    }

    /**
     * Leaves the conference if it has been {@link Conference#join(String) joined}. The leaving is a asynchronous
     * operation which assumes closing all connections with the server and freeing all allocated resources. The method
     * returns a {@link CompletableFuture} that either resolves (if leaving succeed) or throws an exception (if leaving
     * failed). After leaving all the objects related to the conference shouldn't be used again.
     */
    public CompletableFuture<Void> exit() {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                if (recoveryFuture != null) {
                    recoveryFuture.cancel(false);
                    recoveryFuture = null;
                }
                if (me != null) {
                    me.destroy();
                    me = null;
                }
                for (Participant participant : participants) {
                    participant.destroy();
                }
                subscription.close();
                if (this.ws != null) {
                    ws.close();
                    ws = null;
                }
                context.destroy();
                result.complete(null);
            } catch (Exception exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    /**
     * Returns the ID of the conference. The ID is unique and never changes.
     *
     * @return The ID of the conference.
     */
    public String getId() {
        return id;
    }

    /**
     * @deprecated This method is deprecated and will be removed soon.
     */
    @Deprecated
    public ConferenceProfile getProfile() {
        return profile;
    }

    /**
     * Returns the current name of the conference.
     *
     * @return The current name of the conference
     */
    public String getName() {
        return name;
    }

    /**
     * Changes the name of the conference. Only a {@link ParticipantRole#MODERATOR MODERATOR} can change the name of
     * the conference. This is an asynchronous operation, that's why this method returns a {@link CompletableFuture}
     * that resolves when the name changing is completed.
     *
     * @param name The new name for the conference
     * @return The {@link CompletableFuture} that resolves when the renaming is completed
     */
    public CompletableFuture<Void> setName(String name) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("name", name);
                context.newPatchCall("/", json).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    JSONObject json = new JSONObject(body.string());
                                    updateModelItem("/", json, false);
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't set conference name: " + response.code());
                                }
                            }
                            catch (Exception exception) {
                                result.completeExceptionally(exception);
                            }
                        });
                    }

                    @Override
                    public void onFailure(Call call, IOException exception) {
                        context.execute(() -> {
                            result.completeExceptionally(exception);
                        });
                    }

                });
            } catch (JSONException exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    /**
     * Returns the local participant who the conference is tied to.
     *
     * @return The local participant who the conference is tied to
     */
    public Me getMe() {
        return me;
    }

    /**
     * Returns the list of all remote participants.
     *
     * @return The list of remote participants
     */
    public List<Participant> getParticipants() {
        return Collections.unmodifiableList(participants);
    }

    /**
     * Returns remote participant with the given ID or null, if remote participant with the given ID wasn't found.
     *
     * @return The remote participant or null if it wasn't found
     */
    public Participant getParticipantById(String participantId) {
        return (Participant) index.get("/participants/" + participantId);
    }

    /**
     * Checks whether the conference is at the moment being recorded or not.
     *
     * @return The boolean value which indicates if the conference is at the moment being recorded or not.
     */
    public boolean isRecording() {
        return recordingStarted;
    }

    /**
     * Starts recording of the conference into a media file on the server. Only a participant who plays a role of
     * {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can start the
     * recording. The method is asynchronous and returns a {@link CompletableFuture} that resolves when operation is
     * completed.
     *
     * @return The {@link CompletableFuture} that resolves when the operation is completed.
     */
    public CompletableFuture<Void> startRecording() {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            context.newPostCall("/recording/start", new JSONObject()).enqueue(new Callback() {

                @Override
                public void onResponse(Call call, Response response) {
                    context.executeOnMainThread(() -> {
                        try (ResponseBody body = response.body()) {
                            if (response.isSuccessful()) {
                                recordingStarted = true;
                                result.complete(null);
                            } else {
                                throw new IOException("Can't start conference recording: " + response.code());
                            }
                        }
                        catch (Exception exception) {
                            result.completeExceptionally(exception);
                        }
                    });
                }

                @Override
                public void onFailure(Call call, IOException exception) {
                    context.execute(() -> {
                        result.completeExceptionally(exception);
                    });
                }

            });
        });
        return result;
    }

    /**
     * Stops recording of the conference into a media file on the server. Only a participant who plays a role of
     * {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can close the
     * recording. The method is asynchronous and returns a {@link CompletableFuture} that resolves when operation is
     * completed.
     *
     * @return The {@link CompletableFuture} that resolves when the operation is completed.
     */
    public CompletableFuture<Void> stopRecording() {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            context.newPostCall("/recording/stop", new JSONObject()).enqueue(new Callback() {

                @Override
                public void onResponse(Call call, Response response) {
                    context.executeOnMainThread(() -> {
                        try (ResponseBody body = response.body()) {
                            if (response.isSuccessful()) {
                                recordingStarted = false;
                                result.complete(null);
                            } else {
                                throw new IOException("Can't stop conference recording: " + response.code());
                            }
                        }
                        catch (Exception exception) {
                            result.completeExceptionally(exception);
                        }
                    });
                }

                @Override
                public void onFailure(Call call, IOException exception) {
                    context.execute(() -> {
                        result.completeExceptionally(exception);
                    });
                }

            });
        });
        return result;
    }

    /**
     * Returns personalized URL for downloading recording file. Any participant can get the URL, but only the one who
     * plays a role of {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can
     * actually used it for downloading the recording file.
     *
     * @return The personalized URL for downloading recording file.
     */
    public String getRecordingURL() {
        return recordingURL;
    }

    /**
     * This method returns {@link MediaStream} of the conference. The returned stream is a mix of all audios and videos
     * (excluding an audio of the local participant) that participants are at the moment streaming to the conference.
     * The videos in the {@link MediaStream} are arranged using {@link Participant#getLayout() current layout} of the
     * local participant. The returned stream could include one video track and one audio track. The track set depends
     * on the {@link StreamingMode} given as the first argument.
     *
     * @param mode The streaming mode which determines whether the returned {@link MediaStream} should include audio
     *             and video tracks.
     *
     * @return The {@link MediaStream} of the conference.
     */
    public MediaStream getMediaStream(StreamingMode mode) {
        if (!Objects.equals(subscription.getMode(), mode)) {
            subscription.close();
            subscription.open(mode, new JSONObject());
        }
        return subscription.getMediaStream();
    }

    /**
     * @deprecated Use {@link #getMediaStream(StreamingMode)} and {@link Participant#setLayout(ConferenceLayout)} instead.
     */
    @Deprecated
    public MediaStream getMediaStream(StreamingMode mode, ConferenceLayout layout) {
        try {
            if (!Objects.equals(subscription.getMode(), mode) || layout != this.layout) {
                this.layout = layout;
                subscription.close();
                JSONObject data = new JSONObject();
                data.put("layout", layout.toString());
                subscription.open(mode, data);
            }
            return subscription.getMediaStream();
        } catch (JSONException exception) {
            throw new RuntimeException(exception);
        }
    }

    private void updateEntireModel(JSONObject json, boolean fire) throws JSONException {
        updateModelItem("/", json, fire);
        JSONArray participants = json.getJSONArray("participants");
        // Remove missing and offline participants
        Set<String> participantIds = new HashSet<>();
        for (int i = 0; i < participants.length(); i++) {
            JSONObject participant = participants.getJSONObject(i);
            if (participant.getBoolean("online")) {
                participantIds.add(participant.getString("id"));
            }
        }
        for (int i = this.participants.size() - 1; i >= 0; i--) {
            if (!participantIds.contains(this.participants.get(i).getId())) {
                deleteModelItem("/participants/" + this.participants.get(i).getId(), fire);
            }
        }
        // Update existent participants and add new participants
        for (int i = 0; i < participants.length(); i++) {
            JSONObject participantDTO = participants.getJSONObject(i);
            if (participantDTO.getBoolean("online")) {
                if (index.containsKey("/participants/" + participantDTO.getString("id"))) {
                    updateModelItem("/participants/" + participantDTO.getString("id"), participantDTO, fire);
                } else {
                    createModelItem("/participants/" + participantDTO.getString("id"), participantDTO, fire);
                }
            }
        }
        // Add new messages
        JSONArray messages = json.getJSONArray("messages");
        for (int i = 0; i < messages.length(); i++) {
            JSONObject messageDTO = messages.getJSONObject(i);
            createModelItem("/messages/" + messageDTO.get("id"), messageDTO, fire);
        }
    }

    private void createModelItem(String location, JSONObject json, boolean fire) throws JSONException {
        if (location.startsWith("/participants/")) {
            if (json.getBoolean("online")) {
                Participant participant = Participant.fromJSON(context, json);
                participants.add(participant);
                index.put(location, participant);
                if (fire) {
                    context.executeOnMainThread(() -> listener.onParticipantJoined(participant));
                }
            }
        } else if (location.startsWith("/messages/")) {
            Message message = Message.fromJSON(json);
            if (message.isPersistent()) {
                messages.add(message);
                index.put(location, message); // FIXME: Do we really need to index messages, since they are never deleted?
            }
            if (fire) {
                context.executeOnMainThread(() -> listener.onConferenceMessageReceived(message));
            }
        }
    }

    private void updateModelItem(String location, JSONObject json, boolean fire) throws JSONException {
        if (location.equals("/")) {
            this.profile = ConferenceProfile.fromString(json.getString("profile"));
            if (!Objects.equals(this.name, json.getString("name"))) {
                this.name = json.getString("name");
                if (fire) {
                    context.executeOnMainThread(() -> listener.onConferenceNameChanged(this.name));
                }
            }
            if (this.recordingStarted != json.getJSONObject("recording").getBoolean("started")) {
                this.recordingStarted = json.getJSONObject("recording").getBoolean("started");
                if (fire) {
                    if (this.recordingStarted) {
                        context.executeOnMainThread(() -> listener.onConferenceRecordingStarted());
                    } else {
                        context.executeOnMainThread(() -> listener.onConferenceRecordingStopped());
                    }
                }
            }
        } else if (location.startsWith("/participants/")) {
            if (json.getBoolean("online")) {
                if (index.containsKey(location)) {
                    Participant participant = (Participant) index.get(location);
                    if (participant.updateName(json.getString("name"))) {
                        if (fire) {
                            context.executeOnMainThread(() -> listener.onParticipantNameChanged(participant, participant.getName()));
                        }
                    }
                    if (participant.updateRole(ParticipantRole.fromString(json.getString("role")))) {
                        if (fire) {
                            context.executeOnMainThread(() -> listener.onParticipantRoleChanged(participant, participant.getRole()));
                        }
                    }
                    if (participant.updateLayout(ConferenceLayout.fromString(json.getString("layout")))) {
                        if (fire) {
                            context.executeOnMainThread(() -> listener.onParticipantLayoutChanged(participant, participant.getLayout()));
                        }
                    }
                    if (participant.updateMedia(ParticipantMedia.fromJSON(json.getJSONObject("media")))) {
                        if (fire) {
                            context.executeOnMainThread(() -> listener.onParticipantMediaChanged(participant, participant.getMedia().isVideo(), participant.getMedia().isAudio()));
                        }
                    }
                    if (participant.updateSecondaryMedia(ParticipantMedia.fromJSON(json.getJSONObject("secondaryMedia")))) {
                        if (fire) {
                            context.executeOnMainThread(() -> listener.onParticipantSecondaryMediaChanged(participant, participant.getSecondaryMedia().isVideo(), participant.getSecondaryMedia().isAudio()));
                        }
                    }
                } else {
                    this.createModelItem(location, json, fire);
                }
            } else {
                this.deleteModelItem(location, fire);
            }
        }
    }

    private void deleteModelItem(String location, boolean fire) {
        if (location.startsWith("/participants/")) {
            Participant participant = (Participant) index.get(location);
            int participantIndex = this.participants.indexOf(participant);
            if (participantIndex >= 0) {
                this.participants.remove(participantIndex);
                index.remove(location);
                if (fire) {
                    context.executeOnMainThread(() -> listener.onParticipantExited(participant));
                }
            }
        }
    }

}
