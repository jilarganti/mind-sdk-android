package com.mind.api.sdk;

import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Objects;

/**
 * Participant is a human being which is taking part in the conference and communicating with other participants using
 * either an application based on Mind Web/Android/iOS SDK or SIP-enabled software/hardware. A participant on behalf of
 * whom application is interacting with Mind Web SDK is called local, whereas all other participants are considered to
 * be remote (but each of them is local from its point of view).
 * <p>
 * {@link Participant} class is used for representing remote participant and contains a set of methods for getting and
 * setting participant parameters and for getting primary and secondary media streams of the participant:
 * <pre>
 *     Participant participant = conference.getParticipantById("<PARTICIPANT_ID>");
 *
 *     Video primaryVideo = findViewById(R.id.primaryVideo);
 *     MediaStream primaryStream = participant.getMediaStream();
 *     primaryVideo.setMediaStream(primaryStream);
 *
 *     Video secondaryVideo = findViewById(R.id.primaryVideo);
 *     MediaStream secondaryStream = participant.getSecondaryMediaStream();
 *     secondaryVideo.setMediaStream(secondaryStream);
 * </pre>
 */
@MainThread
public class Participant {

    static Participant fromDTO(ConferenceContext context, JSONObject dto) throws JSONException {
        return new Participant(context, dto.getString("id"), dto.getString("name"), ParticipantRole.fromString(dto.getString("role")), ConferenceLayout.fromString(dto.getString("layout")), ParticipantMedia.fromDTO(dto.getJSONObject("media")), ParticipantMedia.fromDTO(dto.getJSONObject("secondaryMedia")));
    }

    // Thread-Safety: all methods of `context` except `executeOnMainThread` are accessed on the main thread only
    final ConferenceContext context;

    // Thread-Safety: immutable references to thread-safe objects
    private final WebRtcSubscription subscription;
    private final WebRtcSubscription secondarySubscription;
    private final MediaStream mediaStream;
    private final MediaStream secondaryMediaStream;

    // Thread-Safety: accessed on the main thread only
    private final String id;
    private String name;
    private ParticipantRole role;
    private ConferenceLayout layout;
    private ParticipantMedia media;
    private ParticipantMedia secondaryMedia;

    Participant(ConferenceContext context, String id, String name, ParticipantRole role, ConferenceLayout layout, ParticipantMedia media, ParticipantMedia secondaryMedia) {
        this.context = context;
        this.id = id;
        this.name = name;
        this.role = role;
        this.layout = layout;
        this.media = media;
        this.subscription = new WebRtcSubscription(context, "/participants/" + id + "/media");
        this.subscription.setConstraints(media.isAudio(), media.isVideo());
        this.mediaStream = MindSDK.createMediaStream(subscription, subscription);
        this.secondaryMedia = secondaryMedia;
        this.secondarySubscription = new WebRtcSubscription(context, "/participants/" + id + "/secondaryMedia");
        this.secondarySubscription.setConstraints(secondaryMedia.isAudio(), secondaryMedia.isVideo());
        this.secondaryMediaStream = MindSDK.createMediaStream(secondarySubscription, secondarySubscription);
    }

    /**
     * Return the ID of the participant. The ID is unique and it never changes.
     *
     * @return The ID of the participant.
     */
    public String getId() {
        return id;
    }

    /**
     * Returns the current name of the participant. The name of the participant is shown above his video the conference
     * media stream and recording.
     *
     * @return The current name of the participant
     */
    public String getName() {
        return name;
    }

    /**
     * Changes the name of the participant. The name of the participant is shown above his video the conference media
     * stream and recording. The local participant can change his name without any restrictions, whereas the name of a
     * remote participant can be changed by a {@link ParticipantRole#MODERATOR MODERATOR} only. This is an asynchronous
     * operation, that's why this method returns a {@link CompletableFuture} that resolves when renaming is completed.
     *
     * @param name The new name for the participant.
     * @return The {@link CompletableFuture} that resolves (on the main thread) when renaming is completed.
     */
    public CompletableFuture<Void> setName(String name) {
        try {
            JSONObject requestDTO = new JSONObject().put("name", name);
            return context.newHttpPatch("/participants/" + id, requestDTO).thenAccept((responseDTO) -> {
                Participant.this.name = name;
            });
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /**
     * Returns the current role of the participant. The role defines a set of operations which the participant can do.
     *
     * @return The current role of the participant
     */
    public ParticipantRole getRole() {
        return role;
    }

    /**
     * Changes the {@link ParticipantRole role} of the participant. The role defines a set of operations which the
     * participant can do. Only a {@link ParticipantRole#MODERATOR MODERATOR} can change the role of any participant.
     * This is an asynchronous operation, that's why this method returns a {@link CompletableFuture} that resolves when
     * role changing is completed.
     *
     * @param role The new role for the participant.
     * @return The {@link CompletableFuture} that resolves (on the main thread) when role changing is completed.
     */
    public CompletableFuture<Void> setRole(ParticipantRole role) {
        try {
            JSONObject requestDTO = new JSONObject().put("role", role);
            return context.newHttpPatch("/participants/" + id, requestDTO).thenAccept((responseDTO) -> {
                Participant.this.role = role;
            });
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /**
     * Returns current layout of the participant.
     *
     * @return The current layout of the participant
     */
    public ConferenceLayout getLayout() {
        return layout;
    }

    /**
     * Changes the {@link ConferenceLayout} layout of the participant. The layout determines arrangement of videos in
     * {@link Conference#getMediaStream() conference media stream}. The local participant can change his layout without
     * any restrictions, whereas the layout of a remote participant can be changed by an application or {@link
     * ParticipantRole MODERATOR} only. This is an asynchronous operation, that's why this method returns a {@link
     * CompletableFuture} that resolves when layout changing is completed.
     *
     * @param layout The layout for the participant
     * @return The {@link CompletableFuture} that resolves (on the main thread) when layout changing is completed.
     */
    public CompletableFuture<Void> setLayout(ConferenceLayout layout) {
        try {
            JSONObject requestDTO = new JSONObject().put("layout", layout);
            return context.newHttpPatch("/participants/" + id, requestDTO).thenAccept((responseDTO) -> {
                Participant.this.layout = layout;
            });
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /**
     * @deprecated Use {@link #isStreamingVideo()} and {@link #isStreamingAudio()} instead.
     */
    @Deprecated
    public ParticipantMedia getMedia() {
        return media;
    }

    /**
     * Checks whether the participant is at the moment streaming primary video (i.e. video taken from his camera). If
     * both this method and {@link Participant#isStreamingAudio()}  return `false` then the participant is not at the
     * moment streaming primary media stream to the conference at all.
     *
     * @return The boolean value which indicates whether the participant is streaming primary media stream with video
     *         or not.
     */
    public boolean isStreamingVideo() {
        return media.isVideo();
    }

    /**
     * Checks whether the participant is at the moment streaming primary audio (i.e. audio taken from his microphone).
     * If both this method and {@link Participant#isStreamingVideo()} return `false` then the participant is not at the
     * moment streaming primary media stream to the conference at all.
     *
     * @return The boolean value which indicates whether the participant is streaming primary media stream with audio
     *         or not.
     */
    public boolean isStreamingAudio() {
        return media.isAudio();
    }

    /**
     * Returns {@link MediaStream primary media stream} of the participant. The primary media stream is intended to be
     * used for streaming participant's video taken from his camera and participant's voice taken from his microphone.
     * The returned stream can be played with a help of {@link Video video view}. The primary media stream is available
     * at any time, even if the participant is not streaming neither primary video nor primary audio at the moment.
     *
     * @return The primary media stream of the participant.
     */
    public MediaStream getMediaStream() {
        return mediaStream;
    }

    /**
     * @deprecated Use {@link #getMediaStream()} instead.
     */
    @Deprecated
    public MediaStream getMediaStream(StreamingMode mode) {
        mediaStream.setMode(MediaStreamMode.of(mode.isAudio(), mode.isVideo()));
        return mediaStream;
    }

    /**
     * @deprecated Use {@link #isStreamingSecondaryVideo()} and {@link #isStreamingSecondaryAudio()} instead.
     */
    @Deprecated
    public ParticipantMedia getSecondaryMedia() {
        return secondaryMedia;
    }

    /**
     * Checks whether the participant is at the moment streaming secondary video (i.e. an arbitrary content with video).
     * If both this method and {@link Participant#isStreamingSecondaryAudio()} return `false` then the participant is
     * not at the moment streaming secondary media stream to the conference at all.
     *
     * @return The boolean value which indicates whether the participant is streaming secondary media stream with video
     *         or not.
     */
    public boolean isStreamingSecondaryVideo() {
        return secondaryMedia.isVideo();
    }

    /**
     * Checks whether the participant is at the moment streaming secondary audio (i.e. an arbitrary content with audio).
     * If both this method and {@link Participant#isStreamingSecondaryVideo()} return `false` then the participant is
     * not at the moment streaming secondary media stream to the conference at all.
     *
     * @return The boolean value which indicates whether the participant is streaming secondary media stream with audio
     *         or not.
     */
    public boolean isStreamingSecondaryAudio() {
        return secondaryMedia.isAudio();
    }

    /**
     * Returns {@link MediaStream secondary media stream} of the participant. The secondary media stream is intended be
     * used for streaming an arbitrary audio/video content, e.g. for sharing a screen of participant's computer. The
     * returned stream can be played with a help of {@link Video video view}. The secondary media stream is available
     * at any time, even if the participant is not streaming neither secondary video nor secondary audio at the moment.
     *
     * @return The secondary media stream of the participant.
     */
    public MediaStream getSecondaryMediaStream() {
        return secondaryMediaStream;
    }

    /**
     * @deprecated Use {@link #getSecondaryMediaStream()} instead.
     */
    @Deprecated
    public MediaStream getSecondaryMediaStream(StreamingMode mode) {
        secondaryMediaStream.setMode(MediaStreamMode.of(mode.isAudio(), mode.isVideo()));
        return secondaryMediaStream;
    }

    void update(JSONObject dto, boolean fire) throws JSONException {
        String name = dto.getString("name");
        if (!Objects.equals(this.name, name)) {
            this.name = name;
            if (fire) {
                context.fireOnParticipantNameChanged(this);
            }
        }
        ParticipantRole role = ParticipantRole.fromString(dto.getString("role"));
        if (this.role != role) {
            this.role = role;
            if (fire) {
                context.fireOnParticipantRoleChanged(this);
            }
        }
        ConferenceLayout layout = ConferenceLayout.fromString(dto.getString("layout"));
        if (this.layout != layout) {
            this.layout = layout;
            if (fire) {
                context.fireOnParticipantLayoutChanged(this);
            }
        }
        ParticipantMedia media = ParticipantMedia.fromDTO(dto.getJSONObject("media"));
        if (!Objects.equals(this.media, media)) {
            this.media = media;
            this.subscription.setConstraints(media.isAudio(), media.isVideo());
            if (fire) {
                context.fireOnParticipantMediaChanged(this);
            }
        }
        ParticipantMedia secondaryMedia = ParticipantMedia.fromDTO(dto.getJSONObject("secondaryMedia"));
        if (!Objects.equals(this.secondaryMedia, secondaryMedia)) {
            this.secondaryMedia = secondaryMedia;
            this.secondarySubscription.setConstraints(secondaryMedia.isAudio(), secondaryMedia.isVideo());
            if (fire) {
                context.fireOnParticipantSecondaryMediaChanged(this);
            }
        }
    }

    void destroy() {
        subscription.destroy();
        secondarySubscription.destroy();
    }

}
