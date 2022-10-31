package com.mind.api.sdk;

import android.util.Log;
import androidx.annotation.MainThread;

/**
 * @deprecated Use {@link SessionListener} with {@link MindSDK#join2(String, String, SessionListener)} instead.
 */
@Deprecated
@MainThread
public interface ConferenceListener {

    String LOGGER_TAG = "MindSDK";

    /**
     * @deprecated
     */
    @Deprecated
    default void onConferenceNameChanged(Conference conference) {
        Log.i(LOGGER_TAG, "Conference " + conference.getId() + " name changed: " + conference.getName());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onConferenceRecordingStarted(Conference conference) {
        Log.i(LOGGER_TAG, "Conference " + conference.getId() + " recording started");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onConferenceRecordingStopped(Conference conference) {
        Log.i(LOGGER_TAG, "Conference " + conference.getId() + " recording stopped");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onConferenceEnded(Conference conference) {
        Log.i(LOGGER_TAG, "Conference " + conference.getId() + " ended");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantJoined(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " joined");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantExited(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " exited");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantNameChanged(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " name changed: " + participant.getName());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantPriorityChanged(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " priority changed: " + participant.getPriority());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantRoleChanged(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " role changed: " + participant.getRole());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantLayoutChanged(Participant participant) {}

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantMediaChanged(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " media changed: " + participant.isStreamingAudio() + ", " + participant.isStreamingVideo());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onParticipantSecondaryMediaChanged(Participant participant) {
        Log.i(LOGGER_TAG, "Participant " + participant.getId() + " secondary media changed: " + participant.isStreamingSecondaryAudio() + ", " + participant.isStreamingSecondaryVideo());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeExpelled(Me me) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " expelled");
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeNameChanged(Me me) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " name changed: " + me.getName());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMePriorityChanged(Me me) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " priority changed: " + me.getPriority());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeRoleChanged(Me me) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " role changed: " + me.getRole());
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeLayoutChanged(Me me) {}

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeReceivedMessageFromApplication(Me me, String message) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " received message from the application: " + message);
    }

    /**
     * @deprecated
     */
    @Deprecated
    default void onMeReceivedMessageFromParticipant(Me me, String message, Participant participant) {
        Log.i(LOGGER_TAG, "Me " + me.getId() + " received message from participant " + participant.getId() + ": " + message);
    }

}
