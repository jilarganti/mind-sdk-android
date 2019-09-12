package com.mind.api.sdk;

/**
 * @deprecated Recent versions of Mind API use automatic quality adaptation, so there is no need to set profile anymore.
 */
@Deprecated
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
