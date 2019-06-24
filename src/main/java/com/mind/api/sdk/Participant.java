package com.mind.api.sdk;


import android.content.Context;

import android.os.Handler;
import android.os.Looper;
import org.webrtc.VideoCapturer;
import org.webrtc.VideoTrack;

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

public class Participant implements Serializable
{
    private Conference conference;
    private String id;
    private String url;
    private String name;
    private ParticipantRole role;
    private boolean online;

    private StreamingMode media;
    private transient WebRtcPublication publication;
    private transient WebRtcSubscription subscription;

    private StreamingMode secondaryMedia;
    private transient WebRtcPublication secondaryPublication;
    private transient WebRtcSubscription secondarySubscription;

    Participant(Conference conference, String id)
    {
        this(conference, id, null, null, null, null);
    }

    Participant(Conference conference, String id, String name, ParticipantRole role, StreamingMode media, StreamingMode secondaryMedia)
    {
        this.conference = conference;
        this.id = id;
        this.name = name;
        this.role = role;
        this.url = conference.getUrl() + "participants/" + id;

        this.media = media;
        this.subscription = new WebRtcSubscription(this.url + "/media", conference.getToken());
        this.publication = new WebRtcPublication(this.url + "/media", conference.getToken());

        this.secondaryMedia = secondaryMedia;
        this.secondaryPublication = new WebRtcPublication(this.url + "/secondaryMedia", conference.getToken());
        this.secondarySubscription = new WebRtcSubscription(this.url + "/secondaryMedia", conference.getToken());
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

    Conference getConference()
    {
        return conference;
    }

    public boolean isOnline()
    {
        return online;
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

    /**
     * Checks whether the participant is at the moment streaming primary video and audio.
     *
     * @return The {@link StreamingMode} value which indicates whether the participant is streaming primary media stream
     * with video and audio or not.
     */
    public StreamingMode getMedia()
    {
        return media;
    }

    /**
     * Checks whether the participant is at the moment streaming secondary video and audio.
     *
     * @return The {@link StreamingMode} value which indicates whether the participant is streaming secondary media stream
     * with video and audio or not.
     */
    public StreamingMode getSecondaryMedia()
    {
        return secondaryMedia;
    }

    void updateEntireModel(Participant participant, ConferenceListener listener)
    {
        if (!Objects.equals(name, participant.getName()))
        {
            name = participant.getName();
            if (listener != null)
            {
                new Handler(Looper.getMainLooper()).post(() -> listener.onParticipantNameChanged(this, name));
            }
        }
        if (!Objects.equals(role, participant.getRole()))
        {
            role = participant.getRole();
            if (listener != null)
            {
                new Handler(Looper.getMainLooper()).post(() -> listener.onParticipantRoleChanged(this, role));
            }
        }
        if (!Objects.equals(media, participant.getMedia()))
        {
            media = participant.getMedia();
            if (listener != null)
            {
                new Handler(Looper.getMainLooper()).post(() -> listener.onParticipantMediaChanged(this, media.isVideo(), media.isAudio()));
            }
        }
        if (!Objects.equals(secondaryMedia, participant.getSecondaryMedia()))
        {
            secondaryMedia = participant.getSecondaryMedia();
            if (listener != null)
            {
                new Handler(Looper.getMainLooper()).post(() -> listener.onParticipantSecondaryMediaChanged(this, secondaryMedia.isVideo(), secondaryMedia.isAudio()));
            }
        }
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
    }


    /**
     * Returns primary stream (VideoTrack) of the participant. The primary media stream is intended to be used for streaming
     * participant's video taken from his camera and participant's voice taken from his microphone, thereby the
     * returned stream could include one video track and one audio track. The set of the tracks depends on the specified
     * {@link StreamingMode streaming mode} and the participant himself: whether he is at the moment streaming
     * video and audio. Note that the set of tracks in the returned `MediaStream` might be changed afterwards: video or
     * audio tracks can be added or removed if the participant started or stopped streaming primary video or audio,
     * respectively, but the track would be never added if it was beyond the specified streaming mode.
     *
     * @param mode The streaming mode which determines whether the returned stream should include
     *             audio and video tracks.
     * @returns The primary stream which participant is streaming to the conference at the moment.
     */
    public Observable<VideoTrack> getMediaStream(Context context, StreamingMode mode)
    {
        if (this.equals(this.conference.getMe()))
        {
            throw new Error("MediaStream can be got for remote participant only");
        }
        if (this.subscription.isClosed() || !subscription.getMode().equals(mode))
        {
            this.subscription.close();
            return this.subscription.open(context, mode);
        }
        return Observable.just(subscription.getVideoTrack());
    }
}
