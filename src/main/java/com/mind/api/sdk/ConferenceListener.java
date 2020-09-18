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
public interface ConferenceListener {

    String LOGGER_TAG = "MindSDK";

    /**
     * This method is called when the name of the conference is changed by either the server part of your application
     * or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference which name was changed.
     */
    default void onConferenceNameChanged(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceNameChanged` not overridden");
    }

    /**
     * This method is called when the recording of the conference is started/resumed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference the recording of which was started or resumed.
     */
    default void onConferenceRecordingStarted(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStarted` method not overridden");
    }

    /**
     * This method is called when the recording of the conference is paused/stopped by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param conference The conference the recording of which was paused or stopped.
     */
    default void onConferenceRecordingStopped(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStopped` method not overridden");
    }

    /**
     * This method is called when the conference is ended by the server part of your application.
     *
     * @param conference The conference that was ended.
     */
    default void onConferenceEnded(Conference conference) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceEnded` method not overridden");
    }

    /**
     * This method is called when a remote participant joins the conference.
     *
     * @param participant The remote participant who joined the conference.
     */
    default void onParticipantJoined(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantJoined` method not overridden");
    }

    /**
     * This method is called when a remote participant leaves the conference because of his own will or because the
     * server part of your application expelled him.
     *
     * @param participant The remote participant who left the conference.
     */
    default void onParticipantExited(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantExited` method not overridden");
    }

    /**
     * This method is called when the name of a remote participant is changed by the server part of your application or
     * by one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator} or by the
     * participant himself.
     *
     * @param participant The remote participant whose name was changed.
     */
    default void onParticipantNameChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantNameChanged` method not overridden");
    }

    /**
     * This method is called when the role of a remote participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param participant The remote participant whose role was changed.
     */
    default void onParticipantRoleChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantRoleChanged` method not overridden");
    }

    /**
     * This method is called when the layout of a remote participant is changed by the server part of your application
     * or by one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator} or by the
     * participant himself.
     *
     * @param participant The remote participant whose layout was changed.
     */
    default void onParticipantLayoutChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantLayoutChanged` method not overridden");
    }

    /**
     * This method is called when a remote participant starts or stops streaming his primary audio or/and video.
     *
     * @param participant The remote participant who started or stopped streaming his primary audio or/and video.
     */
    default void onParticipantMediaChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantMediaChanged` method not overridden");
    }

    /**
     * This method is called when a remote participant starts or stops streaming his secondary audio or/and video.
     *
     * @param participant The remote participant who started or stopped streaming his secondary audio or/and video.
     */
    default void onParticipantSecondaryMediaChanged(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantSecondaryMediaChanged` method not overridden");
    }

    /**
     * This method is called when the local participant is expelled from the conference by the server part of your
     * application.
     *
     * @param me The local participant who was expelled from the conference.
     */
    default void onMeExpelled(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeExpelled` method not overridden");
    }

    /**
     * This method is called when the name of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose name was changed.
     */
    default void onMeNameChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeNameChanged` method not overridden");
    }

    /**
     * This method is called when the role of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose role was changed.
     */
    default void onMeRoleChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeRoleChanged` method not overridden");
    }

    /**
     * This method is called when the layout of the local participant is changed by either the server part of your
     * application or one of the remote participants who plays a role of a {@link ParticipantRole#MODERATOR moderator}.
     *
     * @param me The local participant whose layout was changed.
     */
    default void onMeLayoutChanged(Me me) {
        Log.w(LOGGER_TAG, "Conference listener `onMeLayoutChanged` method not overridden");
    }

    /**
     * This method is called when the local participant receives a message from the server part of your application.
     *
     * @param me The local participant whose received the message.
     * @param message The text of the message.
     */
    default void onMeReceivedMessageFromApplication(Me me, String message) {
        Log.w(LOGGER_TAG, "Conference listener `onMeReceivedMessageFromApplication` method not overridden");
    }

    /**
     * This method is called when the local participant receives a message from a remote participant.
     *
     * @param me The local participant whose received the message.
     * @param message The text of the message.
     * @param participant The remote participant who sent the message.
     */
    default void onMeReceivedMessageFromParticipant(Me me, String message, Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onMeReceivedMessageFromParticipant` method not overridden");
    }

}
