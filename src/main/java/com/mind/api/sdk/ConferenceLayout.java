package com.mind.api.sdk;

/**
 * ConferenceLayout enumerates all available layouts for arranging videos in {@link Conference#getMediaStream()
 * conference media stream}. The layout of conference media stream for the local participant can be changed with
 * {@link Me#setLayout(ConferenceLayout) setLayout} method of {@link Me} class. If the local participant is a {@link
 * ParticipantRole#MODERATOR moderator} than you also can change the layout of conference media stream for any remote
 * participants with {@link Participant#setLayout(ConferenceLayout) setLayout} method of {@link Participant} class.
 *
 * <pre>
 * Video conferenceVideo = findViewById(R.id.conferenceVideo);
 * conferenceVideo.setMediaStream(conference.getMediaStream());
 * // Make the `conferenceVideo` play the conference media stream in SELECTOR layout
 * me.setLayout(ConferenceLayout.SELECTOR)
 * </pre>
 */
public enum ConferenceLayout {

    /**
     * The `MOSAIC` layout assumes displaying videos of all participants at the same time: the area is divided into
     * equal rectangular areas, each of which is given for video of one of the participants.
     */
    MOSAIC,

    /**
     * The `SELECTOR` layout assumes displaying video of only one participant at any moment—the one who currently is
     * the loudest.
     */
    SELECTOR;

    public static ConferenceLayout fromString(String string) {
        return valueOf(string.toUpperCase());
    }

    @Override
    public String toString() {
        return super.toString().toLowerCase();
    }

}
