package com.mind.api.sdk;

import android.util.Log;
import androidx.annotation.MainThread;

import java.util.UUID;

/**
 * ConferenceListener can be used for getting notifications of all changes in the {@link Conference} made by the server
 * part of your application and remote participants. For example, if one of the remote participants who played a role
 * of a {@link ParticipantRole#MODERATOR moderator} changed the name of the conference, then {@link
 * ConferenceListener#onConferenceNameChanged(Conference) onConferenceNameChanged} method of the listener would be called.
 */
@MainThread
public class ConferenceListener {

    private static final String LOGGER_TAG = "MindSDK";

    /**
     * @deprecated Use {@link #onConferenceNameChanged(Conference)} instead.
     */
    @Deprecated
    public void onConferenceNameChanged(String name) {}

    /**
     * This method is called when the name of the conference is changed by either the server part of your application
     * or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference which name was changed.
     */
    public void onConferenceNameChanged(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceNameChanged` not overridden");
        onConferenceNameChanged(conference.getName());
    }

    /**
     * @deprecated Use {@link #onConferenceRecordingStarted(Conference)} instead.
     */
    @Deprecated
    public void onConferenceRecordingStarted() {}

    /**
     * This method is called when the recording of the conference is started/resumed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference the recording of which was started or resumed.
     */
    public void onConferenceRecordingStarted(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStarted` method not overridden");
        onConferenceRecordingStarted();
    }

    /**
     * @deprecated Use {@link #onConferenceRecordingStopped(Conference)} instead.
     */
    @Deprecated
    public void onConferenceRecordingStopped() {}

    /**
     * This method is called when the recording of the conference is paused/stopped by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference the recording of which was paused or stopped.
     */
    public void onConferenceRecordingStopped(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStopped` method not overridden");
        onConferenceRecordingStopped();
    }

    /**
     * @deprecated Either {@link #onMeReceivedMessageFromApplication} and {@link #onMeReceivedMessageFromParticipant}
     *             instead.
     */
    @Deprecated
    public void onConferenceMessageReceived(Message message) {}

    /**
     * @deprecated Use {@link #onConferenceEnded(Conference)} instead.
     */
    @Deprecated
    public void onConferenceEnded() {}

    /**
     * This method is called when the conference is ended by the server part of your application.
     *
     * @param conference The conference that was ended.
     */
    public void onConferenceEnded(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceEnded` method not overridden");
        onConferenceEnded();
    }

    /**
     * This method is called when a remote participant joins the conference.
     *
     * @param participant The remote participant who joined the conference.
     */
    public void onParticipantJoined(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantJoined` method not overridden");
    }

    /**
     * This method is called when a remote participant leaves the conference because of his own will or because the
     * server part of your application expelled him.
     *
     * @param participant The remote participant who left the conference.
     */
    public void onParticipantExited(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantExited` method not overridden");
    }

    /**
     * @deprecated Use {@link #onMeExpelled} instead.
     */
    @Deprecated
    public void onParticipantExpelled(Participant participant) {}

    /**
     * @deprecated Use {@link #onParticipantNameChanged(Participant)} instead.
     */
    @Deprecated
    public void onParticipantNameChanged(Participant participant, String name) {}

    /**
     * This method is called when the name of a remote participant is changed by the server part of your application or
     * by one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator} or by the
     * participant himself.
     *
     * @param participant The remote participant whose name was changed.
     */
    public void onParticipantNameChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantNameChanged` method not overridden");
        onParticipantNameChanged(participant, participant.getName());
    }

    /**
     * @deprecated Use {@link #onParticipantRoleChanged(Participant)} instead.
     */
    @Deprecated
    public void onParticipantRoleChanged(Participant participant, ParticipantRole participantRole) {}

    /**
     * This method is called when the role of a remote participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param participant The remote participant whose role was changed.
     */
    public void onParticipantRoleChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantRoleChanged` method not overridden");
        onParticipantRoleChanged(participant, participant.getRole());
    }

    /**
     * @deprecated Use {@link #onParticipantLayoutChanged(Participant)} instead.
     */
    @Deprecated
    public void onParticipantLayoutChanged(Participant participant, ConferenceLayout layout) {}

    /**
     * This method is called when the layout of a remote participant is changed by the server part of your application
     * or by one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator} or by the
     * participant himself.
     *
     * @param participant The remote participant whose layout was changed.
     */
    public void onParticipantLayoutChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantLayoutChanged` method not overridden");
        onParticipantLayoutChanged(participant, participant.getLayout());
    }

    /**
     * @deprecated Use {@link #onParticipantMediaChanged(Participant)} instead.
     */
    @Deprecated
    public void onParticipantMediaChanged(Participant participant, boolean video, boolean audio) {}

    /**
     * This method is called when a remote participant starts or stops streaming his primary audio or/and video.
     *
     * @param participant The remote participant who started or stopped streaming his primary audio
     *                                  or/and video.
     */
    public void onParticipantMediaChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantMediaChanged` method not overridden");
        onParticipantMediaChanged(participant, participant.isStreamingVideo(), participant.isStreamingAudio());
    }

    /**
     * @deprecated Use {@link #onParticipantSecondaryMediaChanged(Participant)} instead.
     */
    @Deprecated
    public void onParticipantSecondaryMediaChanged(Participant participant, boolean video, boolean audio) {}

    /**
     * This method is called when a remote participant starts or stops streaming his secondary audio or/and video.
     *
     * @param participant The remote participant who started or stopped streaming his secondary audio
     *                                  or/and video.
     */
    public void onParticipantSecondaryMediaChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantSecondaryMediaChanged` method not overridden");
        onParticipantSecondaryMediaChanged(participant, participant.isStreamingSecondaryVideo(), participant.isStreamingSecondaryAudio());
    }

    /**
     * This method is called when the local participant is expelled from the conference by the server part of your
     * application.
     *
     * @param me The local participant who was expelled from the conference.
     */
    public void onMeExpelled(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeExpelled` method not overridden");
        this.onParticipantExpelled(me);
    }

    /**
     * This method is called when the name of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose name was changed.
     */
    public void onMeNameChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeNameChanged` method not overridden");
        this.onParticipantNameChanged(me, me.getName());
    }

    /**
     * This method is called when the role of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose role was changed.
     */
    public void onMeRoleChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeRoleChanged` method not overridden");
        this.onParticipantRoleChanged(me, me.getRole());
    }

    /**
     * This method is called when the layout of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose layout was changed.
     */
    public void onMeLayoutChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeLayoutChanged` method not overridden");
        this.onParticipantLayoutChanged(me, me.getLayout());
    }

    /**
     * This method is called when the local participant receives a message from the server part of your application.
     *
     * @param me The local participant whose received the message.
     * @param message The text of the message.
     */
    public void onMeReceivedMessageFromApplication(Me me, String message) {
        Log.w(LOGGER_TAG, "Conference listener `onMeReceivedMessageFromApplication` method not overridden");
        this.onConferenceMessageReceived(new Message(UUID.randomUUID().toString(), me.getId(), me.context.getApplicationId(), System.currentTimeMillis(), message, false));
    }

    /**
     * This method is called when the local participant receives a message from a remote participant.
     *
     * @param me The local participant whose received the message.
     * @param message The text of the message.
     * @param participant The remote participant who sent the message.
     */
    public void onMeReceivedMessageFromParticipant(Me me, String message, Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onMeReceivedMessageFromParticipant` method not overridden");
        this.onConferenceMessageReceived(new Message(UUID.randomUUID().toString(), me.getId(), participant.getId(), System.currentTimeMillis(), message, false));
    }

}
