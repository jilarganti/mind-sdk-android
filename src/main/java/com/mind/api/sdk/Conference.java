package com.mind.api.sdk;

import android.util.Log;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A conference is a virtual space with a unique URI where participants can communicate to each other in real-time using
 * audio, video and text. Mind Web SDK uses Conference class to represent the conference from the point of view of the
 * {@link Me local participant}, that's why to get a Conference object you should complete
 * {@link MindSDK#join(String, String, ConferenceListener) joining} on behalf of one of the participants (i.e. using
 * a token of one of them). Among other things the Conference object gives you an access to {@link Conference#getMe local}
 * and {@link Conference#getParticipants remote} participants and {@link Conference#getMediaStream conference media stream}:
 *
 * <pre>
 * String conferenceURI = "https://api.mind.com/&lt;APPLICATION_ID&gt;/&lt;CONFERENCE_ID&gt;";
 * String participantToken = "&lt;PARTICIPANT_TOKEN&gt;";
 * ConferenceListener conferenceListener = new ConferenceListener();
 * MindSDK.join(conferenceURI, participantToken, conferenceListener).thenAccept((me) -> {
 *     Video conferenceVideo = findViewById(R.id.conferenceVideo);
 *     MediaStream conferenceStream = conference.getMediaStream();
 *     conferenceVideo.setMediaStream(conferenceStream);
 * }));
 * </pre>
 */
@MainThread
public class Conference {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: immutable references to thread-safe objects
    private final String uri;
    private final WebRtcSubscription subscription;
    private final MediaStream mediaStream;

    // Thread-Safety: all methods of `context` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceContext context;

    // Thread-Safety: accessed on the main thread only
    private ConferenceWebSocket ws;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private final List<String> notifications;
    private String name;
    private Me me;
    private final List<Participant> participants;
    private final List<Message> messages;
    private final Map<String, Object> index;
    private String recordingURL;
    private boolean recordingStarted;

    /**
     * @deprecated Use {@link MindSDK#join(String, String, ConferenceListener)} instead.
     */
    @Deprecated
    public Conference(String uri, ConferenceListener listener) {
        if (uri == null || !uri.matches("^https?://[^/]+/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/?$")) {
            throw new Error("Conference URI is malformed");
        }
        this.uri = uri.replaceFirst("/+$", "");
        this.name = null;
        this.participants = new ArrayList<>();
        this.messages = new ArrayList<>();
        this.index = new HashMap<>();
        this.notifications = new LinkedList<>();
        this.context = new ConferenceContext(this.uri, listener != null ? listener : new ConferenceListener());
        this.subscription = new WebRtcSubscription(context, "/media");
        this.mediaStream = new MediaStream(subscription, subscription);
    }

    /**
     * @deprecated Use {@link MindSDK#join(String, String, ConferenceListener)} instead.
     */
    @Deprecated
    public CompletableFuture<Me> join(String token) {
        final CompletableFuture<Me> result = new CompletableFuture<>();
        recordingURL = this.uri + "/recording?access_token=" + token;
        context.prepare(token);
        final AtomicBoolean joined = new AtomicBoolean();
        Consumer<Throwable> recover = (exception) -> {
            if (joined.get()) {
                Log.w(LOGGER_TAG, "Participant session will be reopened in " + recoveryDelay + " seconds after a failure", exception);
                notifications.clear();
                recoveryFuture = context.scheduleOnMainThread(() -> ws.open(), recoveryDelay, TimeUnit.SECONDS);
                recoveryDelay = Math.min(recoveryDelay + 1, 10);
            } else {
                result.completeExceptionally(exception);
            }
        };
        ws = new ConferenceWebSocket(context) {

            @Override
            public void onOpened() {
                Log.d(LOGGER_TAG, "Participant session opened");
                context.newHttpGet("/?detailed=true").thenAccept((responseDTO) -> {
                    try {
                        if (me == null) {
                            me = Me.fromDTO(context, responseDTO.getJSONArray("participants").getJSONObject(0));
                            index.put("/participants/" + me.getId(), me);
                            updateEntireModel(responseDTO, false);
                        } else {
                            updateEntireModel(responseDTO, true);
                        }
                        recoveryDelay = 0;
                        if (!joined.get()) {
                            joined.set(true);
                            result.complete(me);
                            processNotifications();
                        }
                    }
                    catch (Exception exception) {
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
                Log.w(LOGGER_TAG, "Participant session stagnated");
            }

            @Override
            public void onRecovered() {
                Log.w(LOGGER_TAG, "Participant session recovered");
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

    /**
     * @deprecated Use {@link MindSDK#exit(Conference)} instead.
     */
    @Deprecated
    public CompletableFuture<Void> exit() {
        final CompletableFuture<Void> result = new CompletableFuture<>();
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
            subscription.destroy();
            if (ws != null) {
                ws.close();
                ws = null;
            }
            context.destroy();
            result.complete(null);
        } catch (Exception exception) {
            result.completeExceptionally(exception);
        }
        return result;
    }

    /**
     * Returns the ID of the conference. The ID is unique and never changes.
     *
     * @return The ID of the conference.
     */
    public String getId() {
        return context.getConferenceId();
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
     * @return The {@link CompletableFuture} that resolves (on the main thread) when the renaming is completed
     */
    public CompletableFuture<Void> setName(String name) {
        try {
            JSONObject requestDTO = new JSONObject().put("name", name);
            return context.newHttpPatch("/", requestDTO).thenAccept((responseDTO) -> {
                Conference.this.name = name;
            });
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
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
     * @return The {@link CompletableFuture} that resolves (on the main thread) when the operation is completed.
     */
    public CompletableFuture<Void> startRecording() {
        JSONObject requestDTO = new JSONObject();
        return context.newHttpPost("/recording/start", requestDTO).thenAccept((responseDTO) -> {
            recordingStarted = true;
        });
    }

    /**
     * Stops recording of the conference into a media file on the server. Only a participant who plays a role of
     * {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can close the
     * recording. The method is asynchronous and returns a {@link CompletableFuture} that resolves when operation is
     * completed.
     *
     * @return The {@link CompletableFuture} that resolves (on the main thread) when the operation is completed.
     */
    public CompletableFuture<Void> stopRecording() {
        JSONObject requestDTO = new JSONObject();
        return context.newHttpPost("/recording/stop", requestDTO).thenAccept((responseDTO) -> {
            recordingStarted = false;
        });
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
     * This method returns {@link MediaStream media stream} of the conference. The returned stream is a mix of all
     * audios and videos (excluding an audio of the local participant) that participants are at the moment streaming to
     * the conference. The videos in the media stream are arranged using {@link Participant#getLayout() current layout}
     * of the local participant. The returned stream can be played with a help of {@link Video video view}. The stream
     * is available at any time.
     *
     * @return The media steam of the conference.
     */
    public MediaStream getMediaStream() {
        return mediaStream;
    }

    private void updateEntireModel(JSONObject dto, boolean fire) throws JSONException {
        updateModelItem("/", dto, fire);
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
        for (int i = participants.size() - 1; i >= 0; i--) {
            if (!onlineParticipantIDs.contains(participants.get(i).getId())) {
                deleteModelItem("/participants/" + participants.get(i).getId(), fire);
            }
        }
        // Update existent participants and add new participants
        for (int i = 0; i < participantDTOs.length(); i++) {
            JSONObject participantDTO = participantDTOs.getJSONObject(i);
            if (participantDTO.getBoolean("online")) {
                if (index.containsKey("/participants/" + participantDTO.getString("id"))) {
                    updateModelItem("/participants/" + participantDTO.getString("id"), participantDTO, fire);
                } else {
                    createModelItem("/participants/" + participantDTO.getString("id"), participantDTO, fire);
                }
            }
        }
        // Add new messages
        JSONArray messageDTOs = dto.getJSONArray("messages");
        for (int i = 0; i < messageDTOs.length(); i++) {
            JSONObject messageDTO = messageDTOs.getJSONObject(i);
            createModelItem("/messages/" + messageDTO.get("id"), messageDTO, fire);
        }
    }

    /**
     * @deprecated Use {@link #getMediaStream()} instead.
     */
    @Deprecated
    public MediaStream getMediaStream(StreamingMode mode) {
        mediaStream.setMode(MediaStreamMode.of(mode.isAudio(), mode.isVideo()));
        return mediaStream;
    }

    private void createModelItem(String location, JSONObject dto, boolean fire) throws JSONException {
        if (location.startsWith("/participants/")) {
            if (dto.getBoolean("online")) {
                Participant participant = Participant.fromDTO(context, dto);
                participants.add(participant);
                index.put(location, participant);
                if (fire) {
                    context.fireOnParticipantJoined(participant);
                }
            }
        } else if (location.startsWith("/messages/")) {
            Message message = Message.fromDTO(dto);
            if (message.isPersistent()) {
                messages.add(message);
                index.put(location, message); // FIXME: Do we really need to index messages, since they are never deleted?
            }
            if (fire) {
                if (Objects.equals(message.getSentBy(), this.context.getApplicationId())) {
                    this.context.fireOnMeReceivedMessageFromApplication(this.me, message.getText());
                } else {
                    this.context.fireOnMeReceivedMessageFromParticipant(this.me, message.getText(), this.getParticipantById(message.getSentBy()));
                }
            }
        }
    }

    private void updateModelItem(String location, JSONObject dto, boolean fire) throws JSONException {
        if (location.equals("/")) {
            update(dto, fire);
        } else if (location.startsWith("/participants/")) {
            if (dto.getBoolean("online")) {
                if (index.containsKey(location)) {
                    Participant participant = (Participant) index.get(location);
                    participant.update(dto, fire);
                } else {
                    createModelItem(location, dto, fire);
                }
            } else {
                deleteModelItem(location, fire);
            }
        }
    }

    private void deleteModelItem(String location, boolean fire) {
        if (location.equals("/")) {
            context.fireOnConferenceEnded(Conference.this);
            exit();
        } else if (location.startsWith("/participants/me")) {
            context.fireOnMeExpelled(me);
            exit();
        } else if (location.startsWith("/participants/") && index.containsKey(location)) {
            Participant participant = (Participant) index.get(location);
            int participantIndex = participants.indexOf(participant);
            if (participantIndex >= 0) {
                participants.remove(participantIndex);
                index.remove(location);
                if (fire) {
                    context.fireOnParticipantExited(participant);
                }
            }
        }
    }

    private void processNotifications() {
        for (String notification : notifications) {
            try {
                JSONObject json = new JSONObject(notification);
                switch (json.getString("type")) {
                    case "created":
                        createModelItem(json.getString("location"), json.getJSONObject("resource"), true);
                        break;
                    case "updated":
                        updateModelItem(json.getString("location"), json.getJSONObject("resource"), true);
                        break;
                    case "deleted":
                        deleteModelItem(json.getString("location"), true);
                        break;
                }
            }
            catch (JSONException exception) {
                Log.w(LOGGER_TAG, "Can't parse notification `" + notification + "`", exception);
            }
        }
        notifications.clear();
    }

    private void update(JSONObject dto, boolean fire) throws JSONException {
        if (!Objects.equals(this.name, dto.getString("name"))) {
            this.name = dto.getString("name");
            if (fire) {
                context.fireOnConferenceNameChanged(this);
            }
        }
        if (this.recordingStarted != dto.getJSONObject("recording").getBoolean("started")) {
            this.recordingStarted = dto.getJSONObject("recording").getBoolean("started");
            if (fire) {
                if (this.recordingStarted) {
                    context.fireOnConferenceRecordingStarted(this);
                } else {
                    context.fireOnConferenceRecordingStopped(this);
                }
            }
        }
    }

}
