package com.mind.api.sdk;


import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.VideoCapturer;

import java.io.Serializable;
import java.util.Objects;

import io.reactivex.Observable;

/**
 * Participant class represents a participant of a {@link Conference}. It can be a tab of a web-browser running a
 * web-application, or an iOS/Android device running a mobile application, or a desktop application, or finally a SIP
 * or H.323 phone. Mind Android SDK distinguishes local and remote participants. From SDK's point of view the local
 * participant is a tab of a web-browser where SDK was loaded, any other participant is considered to be remote, i.e.
 * there could be only one local participant and a lot of remote.
 * <p>
 * The local participant is created during [joining the conference]{@link Conference#join} and is always available
 * through {@link Conference#getMe} method. The list of remote participants can be got with a help of
 * {@link Conference#getParticipants} method at any time after joining (and before exiting) the conference:
 * <p>
 * <pre>{@code
 * String applicationId = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx";
 * String conferenceId = "yyyyyyyy-yyyy-yyyy-yyyy-yyyyyyyyyyyy";
 * String participantToken = "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz";
 * String participantId = "pppppppp-pppp-pppp-pppp-pppppppppppp";
 * String conference = new Conference("https://api.mind.com/" + applicationId + "/" + conferenceId);
 * // Joining the conference is the only legitimate operation after 'conference' creation
 * conference = new Conference("https://api.mind.com/" + applicationId + "/" + conferenceId, listener);
 * conference.join(participantId, participantToken).subscribe(participant ->
 * {
 * List<Participant> otherParticipants = conference.getParticipants();
 * ...
 * });
 * }</pre>
 */

public class Participant implements Serializable {

    static Participant fromJSON(Conference conference, JSONObject json) throws JSONException {
        return new Participant(conference, json.getString("id"), json.getString("name"), ParticipantRole.fromString(json.getString("role")), ParticipantMedia.fromJSON(json.getJSONObject("media")), ParticipantMedia.fromJSON(json.getJSONObject("secondaryMedia")));
    }

    private Conference conference;
    private String url;
    private String id;
    private String name;
    private ParticipantRole role;
    private ParticipantMedia media;
    private transient WebRtcSubscription subscription;
    private ParticipantMedia secondaryMedia;
    private transient WebRtcSubscription secondarySubscription;

    private transient WebRtcPublication publication;
    private transient WebRtcPublication secondaryPublication;

    private Participant(Conference conference, String id, String name, ParticipantRole role, ParticipantMedia media, ParticipantMedia secondaryMedia)
    {
        this.url = conference.getUrl() + "participants/" + id;
        this.conference = conference;
        this.id = id;
        this.name = name;
        this.role = role;
        this.media = media;
        this.subscription = new WebRtcSubscription(this.url + "/media/", conference.getContext());
        this.secondaryMedia = secondaryMedia;
        this.secondarySubscription = new WebRtcSubscription(this.url + "/secondaryMedia/", conference.getContext());

        this.publication = new WebRtcPublication(this.url + "/media", conference.getToken());
        this.secondaryPublication = new WebRtcPublication(this.url + "/secondaryMedia", conference.getToken());
    }

    /**
     * Return the ID of the participant. The ID is unique and it never changes.
     *
     * @return The ID of the participant.
     */
    public String getId()
    {
        return id;
    }

    /**
     * Returns the current name of the participant. The name of the participant is shown above his video the conference
     * media stream and recording.
     *
     * @return The current name of the participant
     */
    public String getName()
    {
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
    public Observable<Void> setName(String name)
    {
        //TODO
        throw new IllegalArgumentException("Not implemented yet");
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
    public ParticipantRole getRole()
    {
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

    public Observable<Void> setRole(ParticipantRole role)
    {
        //TODO
        throw new IllegalArgumentException("Not implemented yet");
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
    public ParticipantMedia getMedia()
    {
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
    public ParticipantMedia getSecondaryMedia()
    {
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

    /**
     * Sets primary stream for the participant. The primary media stream is intended to be used for streaming
     * participant's video taken from his camera and participant's voice taken from his microphone. The new
     * stream fully and immediately replaces the previous one. This method is defined for the local participant
     * only.
     *
     * @param context       The Android context
     * @param mode          The streaming mode which determines what participant should publish
     * @param videoCapturer The new primary stream for the local participant.
     */

    public Observable<Boolean> setMediaStream(Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        if (!this.equals(this.conference.getMe()))
        {
            throw new Error("MediaStream can be set for local participant only");
        }
        return publication.open(context, mode, videoCapturer);
    }

    void stop()
    {
        publication.close();
        subscription.close();
        secondarySubscription.close();
    }

}
