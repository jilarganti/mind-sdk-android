package com.mind.api.sdk;

import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Participant is a human being which is taking part in the conference and communicating with other participants using
 * either an application based on Mind Web/Android/iOS SDK or SIP-enabled software/hardware. A participant on behalf of
 * whom application is interacting with Mind Web SDK is called local, whereas all other participants are considered to
 * be remote (but each of them is local from its point of view).
 * <p>
 * {@link Me} class used for representing local participant. Actually {@link Me} is a subclass of {@link Participant}
 * class, so that it inherits all public methods of the superclass and adds methods for setting primary and secondary
 * media streams to be streamed on behalf of the participant:
 * <pre>
 *     Me me = conference.getMe();
 *     MediaDeviceRegistry registry = MindSDK.getMediaDeviceRegistry();
 *     MediaStream stream = MediaStream.of(registry.getMicrophone(), registry.getFrontCamera());
 *     me.setMediaStream(stream);
 * </pre>
 */
@MainThread
public class Me extends Participant {

    // Thread-Safety: immutable references to thread-safe objects
    private final WebRtcPublication publication;
    private final WebRtcPublication secondaryPublication;

    static Me fromDTO(ConferenceContext context, JSONObject dto) throws JSONException {
        return new Me(context, dto.getString("id"), dto.getString("name"), ParticipantRole.fromString(dto.getString("role")), ConferenceLayout.fromString(dto.getString("layout")), ParticipantMedia.fromDTO(dto.getJSONObject("media")), ParticipantMedia.fromDTO(dto.getJSONObject("secondaryMedia")));
    }

    private Me(ConferenceContext context, String id, String name, ParticipantRole role, ConferenceLayout layout, ParticipantMedia media, ParticipantMedia secondaryMedia) {
        super(context, id, name, role, layout, media, secondaryMedia);
        this.publication = new WebRtcPublication(context, "/participants/" + id + "/media");
        this.secondaryPublication = new WebRtcPublication(context, "/participants/" + id + "/secondaryMedia");
    }

    @Override
    public ParticipantMedia getMedia() {
        MediaStream stream = publication.getMediaStream();
        return new ParticipantMedia(stream != null && stream.getAudioTrack() != null, stream != null && stream.getVideoTrack() != null);
    }

    @Override
    public boolean isStreamingAudio() {
        MediaStream stream = publication.getMediaStream();
        return stream != null && stream.getAudioTrack() != null;
    }

    @Override
    public boolean isStreamingVideo() {
        MediaStream stream = publication.getMediaStream();
        return stream != null && stream.getVideoTrack() != null;
    }

    @Override
    public MediaStream getMediaStream() {
        return publication.getMediaStream();
    }

    @Override
    public MediaStream getMediaStream(StreamingMode mode) {
        return publication.getMediaStream();
    }

    /**
     * Sets {@link MediaStream primary media stream} for streaming on behalf of the participant. The primary media
     * stream is intended for streaming video and voice taken from camera and microphone, respectively. If primary
     * media stream is already set, then it will replaced with the passed one. Setting `null` stops streaming.
     *
     * @param stream The media stream for streaming on behalf of the participant as primary media stream.
     */
    public void setMediaStream(MediaStream stream) {
        publication.setMediaStream(stream);
    }

    @Override
    public ParticipantMedia getSecondaryMedia() {
        MediaStream stream = secondaryPublication.getMediaStream();
        return new ParticipantMedia(stream != null && stream.getAudioTrack() != null, stream != null && stream.getVideoTrack() != null);
    }

    @Override
    public boolean isStreamingSecondaryAudio() {
        MediaStream stream = secondaryPublication.getMediaStream();
        return stream != null && stream.getAudioTrack() != null;
    }

    @Override
    public boolean isStreamingSecondaryVideo() {
        MediaStream stream = secondaryPublication.getMediaStream();
        return stream != null && stream.getVideoTrack() != null;
    }

    @Override
    public MediaStream getSecondaryMediaStream() {
        return secondaryPublication.getMediaStream();
    }

    @Override
    public MediaStream getSecondaryMediaStream(StreamingMode mode) {
        return secondaryPublication.getMediaStream();
    }

    /**
     * Sets {@link MediaStream secondary media stream} for streaming on behalf of the participant. The secondary media
     * stream is intended for streaming an arbitrary audio/video content (e.g. for sharing a screen or window). If
     * secondary media stream is already set, then it will replaced with the passed one. Setting `null` stops streaming.
     *
     * @param stream The media stream for streaming on behalf of the participant as secondary media stream.
     */
    public void setSecondaryMediaStream(MediaStream stream) {
        secondaryPublication.setMediaStream(stream);
    }

    /**
     * Sends a text message to the application.
     *
     * @param message The text of the message.
     * @return The {@link CompletableFuture} that resolves (on the main thread) when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToApplication(String message) {
        try {
            JSONObject requestDTO = new JSONObject().put("sendTo", context.getApplicationId()).put("text", message).put("persistent", false);
            return context.newHttpPost("/messages", requestDTO).thenAccept((responseDTO) -> {});
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /**
     * Sends a text message to a participant.
     *
     * @param message The text of the message.
     * @param participant The participant which the message should be sent to.
     * @return The {@link CompletableFuture} that resolves (on the main thread) when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToParticipant(String message, Participant participant) {
        try {
            JSONObject requestDTO = new JSONObject().put("sendTo", participant.getId()).put("text", message).put("persistent", false);
            return context.newHttpPost("/messages", requestDTO).thenAccept((responseDTO) -> {});
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /**
     * Sends a text message to all in the conference, i.e. to the application and to all participants at once.
     *
     * @param message The text of the message.
     * @return The {@link CompletableFuture} that resolves (on the main thread) when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToAll(String message) {
        try {
            JSONObject requestDTO = new JSONObject().put("sendTo", context.getConferenceId()).put("text", message).put("persistent", false);
            return context.newHttpPost("/messages", requestDTO).thenAccept((responseDTO) -> {});
        } catch (JSONException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    @Override
    void destroy() {
        publication.destroy();
        secondaryPublication.destroy();
        super.destroy();
    }

}
