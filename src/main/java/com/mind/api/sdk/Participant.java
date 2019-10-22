package com.mind.api.sdk;

import android.support.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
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
 *     MediaStream primaryStream = participant.getMediaStream(StreamingMode.VIDEO_AND_AUDIO);
 *     primaryVideo.setMediaStream(primaryStream);
 *
 *     Video secondaryVideo = findViewById(R.id.primaryVideo);
 *     MediaStream secondaryStream = participant.getSecondaryMediaStream(StreamingMode.VIDEO_ONLY);
 *     secondaryVideo.setMediaStream(secondaryStream);
 * </pre>
 */
@MainThread
public class Participant {

    static Participant fromDTO(ConferenceContext context, JSONObject dto) throws JSONException {
        return new Participant(context, dto.getString("id"), dto.getString("name"), ParticipantRole.fromString(dto.getString("role")), ConferenceLayout.fromString(dto.getString("layout")), ParticipantMedia.fromDTO(dto.getJSONObject("media")), ParticipantMedia.fromDTO(dto.getJSONObject("secondaryMedia")));
    }

    // Thread-Safety: immutable references to thread-safe objects
    private final ConferenceContext context;
    private final WebRtcSubscription subscription;
    private final WebRtcSubscription secondarySubscription;

    // Thread-Safety: accessed only on the main thread
    private final String id;
    private String name;
    private ParticipantRole role;
    private ConferenceLayout layout;
    ParticipantMedia media;
    ParticipantMedia secondaryMedia;

    Participant(ConferenceContext context, String id, String name, ParticipantRole role, ConferenceLayout layout, ParticipantMedia media, ParticipantMedia secondaryMedia) {
        this.context = context;
        this.id = id;
        this.name = name;
        this.role = role;
        this.layout = layout;
        this.media = media;
        this.subscription = new WebRtcSubscription("/participants/" + id + "/media", context);
        this.secondaryMedia = secondaryMedia;
        this.secondarySubscription = new WebRtcSubscription("/participants/" + id + "/secondaryMedia", context);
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
     * @return The {@link CompletableFuture} that resolves when renaming is completed.
     */
    public CompletableFuture<Void> setName(String name) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject();
                dto.put("name", name);
                context.newHttpPatch("/participants/" + id, dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    Participant.this.name = name;
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't set participant name: " + response.code());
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
     * @return The {@link CompletableFuture} that resolves when role changing is completed.
     */
    public CompletableFuture<Void> setRole(ParticipantRole role) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject();
                dto.put("role", role);
                context.newHttpPatch("/participants/" + id, dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    Participant.this.role = role;
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't set participant role: " + response.code());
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
     * Returns current layout of the participant.
     *
     * @return The current layout of the participant
     */
    public ConferenceLayout getLayout() {
        return layout;
    }

    /**
     * Changes the {@link ConferenceLayout} layout of the participant. The layout determines arrangement of videos in
     * {@link Conference#getMediaStream(StreamingMode) conference MediaStream}. The local participant can change his
     * layout without any restrictions, whereas the layout of a remote participant can be changed by an application or
     * {@link ParticipantRole MODERATOR} only. This is an asynchronous operation, that's why this method returns a
     * {@link CompletableFuture} that resolves when layout changing is completed.
     *
     * @param layout The layout for the participant
     * @return The {@link CompletableFuture} that resolves when layout changing is completed.
     */
    public CompletableFuture<Void> setLayout(ConferenceLayout layout) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject dto = new JSONObject();
                dto.put("layout", layout);
                context.newHttpPatch("/participants/" + id, dto).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.executeOnMainThread(() -> {
                            try (ResponseBody body = response.body()) {
                                if (response.isSuccessful()) {
                                    Participant.this.layout = layout;
                                    result.complete(null);
                                } else {
                                    throw new IOException("Can't set participant layout: " + response.code());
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
     * Returns primary {@link MediaStream} of the participant. The primary media stream is intended to be used for
     * streaming participant's video taken from his camera and participant's voice taken from his microphone, thereby
     * the returned stream could include one video track and one audio track. The set of the tracks depends on the
     * specified {@link StreamingMode} and the participant himself: whether he is at the moment streaming video and
     * audio. Note that the set of tracks in the returned `MediaStream` might be changed afterwards: video or audio
     * tracks can be added or removed if the participant started or stopped streaming primary video or audio,
     * respectively, but the track would be never added if it was beyond the specified streaming mode.
     *
     * @param mode The streaming mode which determines whether the returned {@link MediaStream} should include audio
     *             and video tracks.
     *
     * @return The primary {@link MediaStream} which participant is streaming to the conference at the moment.
     */
    public MediaStream getMediaStream(StreamingMode mode) {
        if (!Objects.equals(subscription.getMode(), mode) ) {
            subscription.close();
            subscription.open(mode);
        }
        return subscription.getMediaStream();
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
     * Returns secondary {@link MediaStream} which the participant is streaming to the conference at the moment. The
     * secondary media stream is intended be used for streaming an arbitrary audio/video content, e.g. for sharing a
     * screen of participant's computer, thereby the returned stream could include one video track and one audio track.
     * The set of the tracks depends on the specified {@link StreamingMode} and the participant himself: whether he is
     * at the moment streaming video and audio. Note that the set of tracks in the returned {@link MediaStream} might
     * be changed afterwards: video or audio tracks can be added or removed if the participant started or stopped
     * streaming secondary video or audio, respectively, but the track would be never added if it was beyond the
     * specified streaming mode.
     *
     * @param mode The streaming mode which determines whether the returned {@link MediaStream} should include audio
     *             and video tracks.
     *
     * @return The secondary {@link MediaStream} which participant is streaming to the conference at the moment.
     */
    public MediaStream getSecondaryMediaStream(StreamingMode mode) {
        if (!Objects.equals(secondarySubscription.getMode(), mode) ) {
            secondarySubscription.close();
            secondarySubscription.open(mode);
        }
        return secondarySubscription.getMediaStream();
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
            if (fire) {
                context.fireOnParticipantMediaChanged(this);
            }
        }
        ParticipantMedia secondaryMedia = ParticipantMedia.fromDTO(dto.getJSONObject("secondaryMedia"));
        if (!Objects.equals(this.secondaryMedia, secondaryMedia)) {
            this.secondaryMedia = secondaryMedia;
            if (fire) {
                context.fireOnParticipantSecondaryMediaChanged(this);
            }
        }
    }

    void destroy() {
        subscription.close();
        secondarySubscription.close();
    }

}
