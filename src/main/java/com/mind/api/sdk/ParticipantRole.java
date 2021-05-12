package com.mind.api.sdk;

/**
 * ParticipantRole enumerates all available roles that can be assigned to participants. The role defines a set of
 * permissions which the assignee is granted. If the local participant is a {@link ParticipantRole#MODERATOR moderator}
 * than you can change the role of the local participant with {@link Me#setRole(ParticipantRole) setRole} and the role
 * of any remote participants with {@link Participant#setRole(ParticipantRole) setRole} method of {@link Participant}
 * class.
 *
 * <pre>
 * Me me = conference.getMe();
 * // Turn all remote participants into SPEAKERs if we are permitted to do so
 * if (me.getRole() == ParticipantRole.MODERATOR) {
 *     for (Participant participant : conference.getParticipants()) {
 *         participant.setRole(ParticipantRole.SPEAKER);
 *     }
 * }
 * </pre>
 */
public enum ParticipantRole {

    /**
     * The `ATTENDEE` can join and leave the conference, can change his own name, can send and receive messages, can
     * choose layout for receiving conference media stream, can receive media streams (of the conference and other
     * participants), finally it can stream primary and secondary media streams, but neither of them is mixed into
     * conference media stream and recording.
     */
    ATTENDEE,

    /**
     * The `SPEAKER` can do everything the `ATTENDEE` can, and also its primary media stream is mixed into conference
     * media stream and recording.
     */
    SPEAKER,

    /**
     * The `PRESENTER` can do everything the `SPEAKER` can, and also its secondary media stream is mixed into
     * conference media stream and recording.
     */
    PRESENTER,

    /**
     * The `MODERATOR` can do everything the `PRESENTER` can, and also it can change the name of the conference, can
     * change name, role and layout of any participant, and finally it can start/stop and download recording of the
     * conference.
     */
    MODERATOR;

    public static ParticipantRole fromString(String string) {
        return valueOf(string.toUpperCase());
    }

    @Override
    public String toString() {
        return super.toString().toLowerCase();
    }

}
