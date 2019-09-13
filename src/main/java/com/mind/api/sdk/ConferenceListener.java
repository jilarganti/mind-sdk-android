package com.mind.api.sdk;

import android.support.annotation.MainThread;
import android.util.Log;

/**
 * {@link ConferenceListener} interface defines a set of methods which are used for notifying {@link Me local
 * participant} about changes in the {@link Conference}. Notifications are always sent for changes that were caused by
 * the application or by the actions of remote participants, but they are never sent for changes that were caused by
 * the actions of the local participant himself. For example, if the conference was renamed by the remote participant,
 * then {@link ConferenceListener#onConferenceNameChanged(String)} method would be called, but if it was the local
 * participant who renamed the conference by calling {@link Conference#setName(String)} method, then no notification
 * would be sent.
 */
@MainThread
public class ConferenceListener {

    private static final String LOGGER_TAG = "MindSDK";

    /**
     * Notifies the local participant about changing the name of the conference. The name of the conference could be
     * changed by the application or by any remote participant who played a role of MODERATOR.
     *
     * @param name The new name of the conference
     */
    public void onConferenceNameChanged(String name) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceNameChanged` not overridden");
    }

    /**
     * Notifies the local participant about starting or resuming recording of the conference. The conference recording
     * could be started/resumed by the application or by any remote participant who played a role of MODERATOR.
     */
    public void onConferenceRecordingStarted() {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStarted` method not overridden");
    }

    /**
     * Notifies the local participant about stopping or pausing recording of the conference. The conference recording
     * could be stopped/paused by the application or by any remote participant who played a role of MODERATOR.
     */
    public void onConferenceRecordingStopped() {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceRecordingStopped` method not overridden");
    }

    /**
     * Notifies the local participant about receiving a new message addressed to all the participants in the conference.
     * The message could be send by any remote participant.
     *
     * @param message The received message
     */

    public void onConferenceMessageReceived(Message message) {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceMessageReceived` method not overridden");
    }

    /**
     * Notifies the local participant about the end of the conference. The conference could be ended by the application
     * or by any remote participant who played a role of MODERATOR.
     */
    public void onConferenceEnded() {
        Log.w(LOGGER_TAG, "Conference listener `onConferenceEnded` method not overridden");
    }

    /**
     * Notifies the local participant about a new remote participant who joined the conference.
     *
     * @param participant The remote participant who joined the conference
     */
    public void onParticipantJoined(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantJoined` method not overridden");
    }

    /**
     * Notifies the local participant about a remote participant who left the conference on his own will.
     * of MODERATOR.
     *
     * @param participant The local or remote participant who left the conference
     */
    public void onParticipantExited(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantExited` method not overridden");
    }

    /**
     * Notifies the local participant about the local or remote participant who was expelled from the conference for by
     * the application or by a remote participant who played a role of MODERATOR.
     *
     * @param participant The local or remote participant who was expelled from the conference
     */
    public void onParticipantExpelled(Participant participant) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantExpelled` method not overridden");
    }

    /**
     * Notifies the local participant about changing the name of the local or remote participant. The name of the
     * participant could be changed by himself, by the application or by any remote participant who played a role of
     * MODERATOR. This notification is fired for the local participant only if his name was changed by somebody else.
     *
     * @param participant The local or remote participant whose name was changed
     * @param name        The new name of the participant
     */
    public void onParticipantNameChanged(Participant participant, String name) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantNameChanged` method not overridden");
    }

    /**
     * Notifies the local participant about changing the role of the local or remote participant. The role of the
     * participant could be changed by himself, by the application or by any remote participant who played a role of
     * MODERATOR. This notification is fired for the local participant only if his role was changed by somebody else.
     *
     * @param participant     The local or remote participant whose role was changed
     * @param participantRole The new role of the participant
     */
    public void onParticipantRoleChanged(Participant participant, ParticipantRole participantRole) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantRoleChanged` method not overridden");
    }

    /**
     * Notifies the local participant about changing the layout of the local or remote participant. The layout of the
     * participant could be changed by himself, by the application or by any remote participant who played a role of
     * MODERATOR. This notification is fired for the local participant only if his layout was changed by somebody else.
     *
     * @param participant The local or remote participant whose layout was changed
     * @param layout The new layout of the participant
     */
    public void onParticipantLayoutChanged(Participant participant, ConferenceLayout layout) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantLayoutChanged` method not overridden");
    }

    /**
     * Notifies the local participant about changes in primary media stream of the remote participant. The notification
     * could be about starting streaming the new (previously not streamed) video or audio track, or about stopping
     * streaming the old (previously streamed) video or audio track.
     *
     * @param participant The remote participant whose primary media stream was changed
     */
    public void onParticipantMediaChanged(Participant participant, boolean video, boolean audio) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantMediaChanged` method not overridden");
    }

    /**
     * Notifies the local participant about changes in secondary Media stream of the remote participant. The
     * notification could be about starting streaming the new (previously not streamed) video or audio track, or about
     * stopping streaming the old (previously streamed) video or audio track.
     *
     * @param participant The remote participant whose secondary media stream was changed
     */
    public void onParticipantSecondaryMediaChanged(Participant participant, boolean video, boolean audio) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantSecondaryMediaChanged` method not overridden");
    }

    /**
     * Notifies the local participant about receiving a new message addressed to him (aka a private message). The
     * message could be send by any remote participant.
     *
     * @param participant The local participant whom the messages is addressed to
     * @param message     The received message
     */
    public void onParticipantMessageReceived(Participant participant, Message message) {
        Log.w(LOGGER_TAG, "Conference listener `onParticipantMessageReceived` method not overridden");
    }

}
