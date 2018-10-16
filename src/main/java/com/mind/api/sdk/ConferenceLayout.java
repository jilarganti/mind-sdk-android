package com.mind.api.sdk;

import com.google.gson.annotations.SerializedName;


/**
 * ConferenceLayout enumerates all available layouts for arranging videos in the conference's media stream. Currently
 * there are only two layouts: `MOSAIC` and `SELECTOR`. The local participant is choosing the layout for the conference
 * media stream whenever he is calling {@link Conference#getMediaStream} method.
 */
public enum ConferenceLayout
{
    /**
     * The `MOSAIC` layout assumes displaying videos of all the participants at the same time: the whole video is
     * divided into equal rectangular areas, each of which is given for video of one of the participants.
     */
    @SerializedName("mosaic")
    MOSAIC("mosaic"),

    /**
     * The `SELECTOR` layout assumes displaying video of only one of the participant at any given moment of time—the
     * one who currently is the loudest.
     */

    @SerializedName("selector")
    SELECTOR("selector");

    private final String name;

    private ConferenceLayout(String name)
    {
        this.name = name;
    }

    public String getName()
    {
        return name;
    }

    public boolean equalsName(String otherName)
    {
        return name.equals(otherName);
    }

    public String toString()
    {
        return this.name;
    }
}
