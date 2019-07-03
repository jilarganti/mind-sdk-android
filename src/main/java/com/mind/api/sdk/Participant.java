package com.mind.api.sdk;

import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import java9.util.concurrent.CompletableFuture;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.Serializable;
import java.util.Objects;

import io.reactivex.Observable;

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
 *     MediaStream primaryStream = participants.getMediaStream(StreamingMode.VIDEO_AND_AUDIO);
 *     primaryVideo.setMediaStream(primaryStream);
 *
 *     Video secondaryVideo = findViewById(R.id.primaryVideo);
 *     MediaStream secondaryStream = participants.getSecondaryMediaStream(StreamingMode.VIDEO_ONLY);
 *     secondaryVideo.setMediaStream(secondaryStream);
 * </pre>
 */
public class Participant implements Serializable {

    static Participant fromJSON(Context context, JSONObject json) throws JSONException {
        return new Participant(context, json.getString("id"), json.getString("name"), ParticipantRole.fromString(json.getString("role")), ParticipantMedia.fromJSON(json.getJSONObject("media")), ParticipantMedia.fromJSON(json.getJSONObject("secondaryMedia")));
    }

    private Context context;
    private String id;
    private String name;
    private ParticipantRole role;
    private WebRtcSubscription subscription;
    private WebRtcSubscription secondarySubscription;

    ParticipantMedia media;
    ParticipantMedia secondaryMedia;

    Participant(Context context, String id, String name, ParticipantRole role, ParticipantMedia media, ParticipantMedia secondaryMedia)
    {
        this.context = context;
        this.id = id;
        this.name = name;
        this.role = role;
        this.media = media;
        this.subscription = new WebRtcSubscription(context.getConference().getUrl() + "participants/" + id + "/media/", context);
        this.secondaryMedia = secondaryMedia;
        this.secondarySubscription = new WebRtcSubscription(context.getConference().getUrl() + "participants/" + id + "/secondaryMedia/", context);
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
     * Changes the name of the participant. The name of the participant is shown above his video the conference
     * media stream and recording. The local participant can change his name without any restrictions, whereas the name
     * of a remote participant can be changed by a {@link ParticipantRole#MODERATOR MODERATOR} only. This is an asynchronous
     * operation, that's why this method returns a Observable<Void> that resolves when renaming is completed.
     *
     * @param name The new name for the participant
     * @return The Observable<Void> that resolves when renaming is completed
     */
    public Observable<Void> setName(String name) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("name", name);
                context.newHttpCall(new Request.Builder().url(context.getConference().getUrl() + "participants/" + id).post(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), json.toString())).build()).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.execute(() -> {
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
        return Observable.fromFuture(result, Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }

    boolean updateName(String name) {
        if (!Objects.equals(this.name, name)) {
            this.name = name;
            return true;
        } else {
            return false;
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
     * participant can do. Only a {@link ParticipantRole#MODERATOR MODERATOR} can change the role of any participant. This is an
     * asynchronous operation, that's why this method returns a Observable<Void> that resolves when role changing is completed.
     *
     * @param role The new role for the participant
     * @return The Observable<Void> that resolves when role changing is completed
     */

    public Observable<Void> setRole(ParticipantRole role) {
        final CompletableFuture<Void> result = new CompletableFuture<>();
        context.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("role", role);
                context.newHttpCall(new Request.Builder().url(context.getConference().getUrl() + "participants/" + id).post(RequestBody.create(MediaType.parse("application/json; charset=UTF-8"), json.toString())).build()).enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        context.execute(() -> {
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
        return Observable.fromFuture(result, Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }

    boolean updateRole(ParticipantRole role) {
        if (this.role != role) {
            this.role = role;
            return true;
        } else {
            return false;
        }
    }

    /**
     * Checks whether the participant is at the moment streaming primary video and audio.
     *
     * @return The {@link StreamingMode} value which indicates whether the participant is streaming primary media stream
     * with video and audio or not.
     */
    public ParticipantMedia getMedia() {
        return media;
    }

    boolean updateMedia(ParticipantMedia media) {
        if (!Objects.equals(this.media, media)) {
            this.media = media;
            return true;
        } else {
            return false;
        }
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
        if (subscription.isClosed() || !Objects.equals(subscription.getMode(), mode) ) {
            subscription.close();
            subscription.open(mode, new JSONObject());
        }
        return subscription.getMediaStream();
    }

    /**
     * Checks whether the participant is at the moment streaming secondary video and audio.
     *
     * @return The {@link StreamingMode} value which indicates whether the participant is streaming secondary media stream
     * with video and audio or not.
     */
    public ParticipantMedia getSecondaryMedia() {
        return secondaryMedia;
    }

    boolean updateSecondaryMedia(ParticipantMedia secondaryMedia) {
        if (!Objects.equals(this.secondaryMedia, secondaryMedia)) {
            this.secondaryMedia = secondaryMedia;
            return true;
        } else {
            return false;
        }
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
        if (secondarySubscription.isClosed() || !Objects.equals(secondarySubscription.getMode(), mode) ) {
            secondarySubscription.close();
            secondarySubscription.open(mode, new JSONObject());
        }
        return secondarySubscription.getMediaStream();
    }

    void stop() {
        subscription.close();
        secondarySubscription.close();
    }

}
