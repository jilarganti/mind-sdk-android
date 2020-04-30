package com.mind.api.sdk;

import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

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
        this.publication = new WebRtcPublication("/participants/" + id + "/media", context);
        this.secondaryPublication = new WebRtcPublication("/participants/" + id + "/secondaryMedia", context);
    }

    @Override
    public MediaStream getMediaStream(StreamingMode mode) {
        return publication.getMediaStream();
    }

    /**
     * Sets primary {@link MediaStream} for streaming on behalf of the participant. The primary media stream is
     * intended for streaming video and voice taken from camera and microphone, respectively, which participant is
     * using at the moment. If primary media stream is already set, then it will replaced with the passed one. Setting
     * `null` stops streaming.
     *
     * @param stream The {@link MediaStream} for streaming on behalf of the participant as primary media stream.
     */
    public void setMediaStream(MediaStream stream) {
        if (stream == null || stream.getAudioTrack() == null && stream.getVideoTrack() == null) {
            this.publication.close(true);
            this.media = new ParticipantMedia(false, false);
        } else {
            this.publication.open(stream);
            this.media = new ParticipantMedia(stream.getAudioTrack() != null, stream.getVideoTrack() != null);
        }
    }

    @Override
    public MediaStream getSecondaryMediaStream(StreamingMode mode) {
        return secondaryPublication.getMediaStream();
    }

    /**
     * Sets secondary {@link MediaStream} for streaming on behalf of the participant. The secondary media stream is
     * intended for streaming an arbitrary audio/video content (e.g. for sharing a screen or window). If secondary
     * media stream is already set, then it will replaced with the passed one. Setting `null` stops streaming.
     *
     * @param stream The {@link MediaStream} for streaming on behalf of the participant as secondary media stream.
     */
    public void setSecondaryMediaStream(MediaStream stream) {
        if (stream == null || stream.getAudioTrack() == null && stream.getVideoTrack() == null) {
            this.secondaryPublication.close(true);
            this.secondaryMedia = new ParticipantMedia(false, false);
        } else {
            this.secondaryPublication.open(stream);
            this.secondaryMedia = new ParticipantMedia(stream.getAudioTrack() != null, stream.getVideoTrack() != null);
        }
    }

    /**
     * Sends a text message to the application.
     *
     * @param message The text of the message.
     * @return The {@link CompletableFuture} that resolves when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToApplication(String message) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject().put("sendTo", context.getApplicationId()).put("text", message).put("persistent", false);
                context.newHttpPost("/messages", dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't send message: " + response.code());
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
     * Sends a text message to a participant.
     *
     * @param message The text of the message.
     * @param participant The participant which the message should be sent to.
     * @return The {@link CompletableFuture} that resolves when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToParticipant(String message, Participant participant) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject().put("sendTo", participant.getId()).put("text", message).put("persistent", false);
                context.newHttpPost("/messages", dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't send message: " + response.code());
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
     * Sends a text message to all in the conference, i.e. to the application and to all participants at once.
     *
     * @param message The text of the message.
     * @return The {@link CompletableFuture} that resolves when sending is completed.
     */
    public CompletableFuture<Void> sendMessageToAll(String message) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject().put("sendTo", context.getConferenceId()).put("text", message).put("persistent", false);
                context.newHttpPost("/messages", dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't send message: " + response.code());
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

    @Override
    void destroy() {
        publication.close(false);
        secondaryPublication.close(false);
        super.destroy();
    }

}
