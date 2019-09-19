package com.mind.api.sdk;

/**
 * ConferenceLayout enumerates all available layouts for arranging videos in the conference's media stream. Currently
 * there are only two layouts: `MOSAIC` and `SELECTOR`. The layout of local participant can be changed with a help of
 * {@link Me#setLayout(ConferenceLayout)} method. If local participant is a {@link ParticipantRole#MODERATOR} than he
 * can change layout of any remote participants with {@link Participant#setLayout(ConferenceLayout)} method.
 */
public enum ConferenceLayout {

    /**
     * The `MOSAIC` layout assumes displaying videos of all the participants at the same time: the whole video is
     * divided into equal rectangular areas, each of which is given for video of one of the participants.
     */
    MOSAIC,

    /**
     * The `SELECTOR` layout assumes displaying video of only one of the participant at any given moment of time—the
     * one who currently is the loudest.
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
