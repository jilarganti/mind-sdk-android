package com.mind.api.sdk;

/**
 * ConferenceProfile enumerates all available conference profiles which define the quality of the conference media
 * stream and the quality of the conference recording. Currently there are three conference profiles: {@link ConferenceProfile#HIGH}, {@link ConferenceProfile#MIDDLE}
 * and {@link ConferenceProfile#LOW}. The profile is selected as one of the conference parameters at the time of creation and can't be changed.
 */
public enum ConferenceProfile {

    /**
     * The `HIGH` profile assumes that media stream of the conference will be... TODO
     */
    HIGH,

    /**
     * The `MIDDLE` profile assumes that media stream of the conference will be... TODO
     */
    MIDDLE,

    /**
     * The `LOW` profile assumes that media stream of the conference will be... TODO
     */
    LOW;

    public static ConferenceProfile fromString(String string) {
        return valueOf(string.toUpperCase());
    }

    @Override
    public String toString() {
        return super.toString().toLowerCase();
    }

}
