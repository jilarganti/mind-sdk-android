package com.mind.api.sdk;

import com.google.gson.annotations.SerializedName;

/**
 * ConferenceProfile enumerates all available conference profiles which define the quality of the conference media
 * stream and the quality of the conference recording. Currently there are three conference profiles: {@link ConferenceProfile#HIGH}, {@link ConferenceProfile#MIDDLE}
 * and {@link ConferenceProfile#LOW}. The profile is selected as one of the conference parameters at the time of creation and can't be changed.
 */
public enum ConferenceProfile
{
    /**
     * The `HIGH` profile assumes that media stream of the conference will be... TODO
     */
    @SerializedName("high")
    HIGH("high"),

    /**
     * The `MIDDLE` profile assumes that media stream of the conference will be... TODO
     */
    @SerializedName("middle")
    MIDDLE("middle"),

    /**
     * The `LOW` profile assumes that media stream of the conference will be... TODO
     */
    @SerializedName("low")
    LOW("low");

    private final String name;

    private ConferenceProfile(String name)
    {
        this.name = name;
    }

    public String getName()
    {
        return name;
    }
}
