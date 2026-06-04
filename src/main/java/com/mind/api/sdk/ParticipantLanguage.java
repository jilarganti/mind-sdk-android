package com.mind.api.sdk;

/**
 * ParticipantLanguage enumerates all available preferred languages for remote and local participants. The preferred
 * language of a participant is the code of a language that the participant speaks and prefers to hear from other
 * participants. If the local participant is a {@link ParticipantRole#MODERATOR moderator} than you can change the
 * preferred language of the local participant with {@link Me#setLanguage(ParticipantLanguage) setLanguage} method of
 * {@link Me} class and the preferred language of any remote participant with {@link
 * Participant#setLanguage(ParticipantLanguage) setLanguage} method of {@link Participant} class.
 *
 * <pre>
 * Me me = conference.getMe();
 * // Change the preferred language of the local participant to Spanish if we are permitted to do so
 * if (me.getRole() == ParticipantRole.MODERATOR) {
 *     me.setLanguage(ParticipantLanguage.ES);
 * }
 * </pre>
 */
public enum ParticipantLanguage {

    /**
     * Arabic language.
     */
    AR,

    /**
     * Czech language.
     */
    CS,

    /**
     * Danish language.
     */
    DA,

    /**
     * German language.
     */
    DE,

    /**
     * English language.
     */
    EN,

    /**
     * Spanish language.
     */
    ES,

    /**
     * Finnish language.
     */
    FI,

    /**
     * French language.
     */
    FR,

    /**
     * Hindi language.
     */
    HI,

    /**
     * Hungarian language.
     */
    HU,

    /**
     * Icelandic language.
     */
    IS,

    /**
     * Italian language.
     */
    IT,

    /**
     * Japanese language.
     */
    JA,

    /**
     * Korean language.
     */
    KO,

    /**
     * Dutch language.
     */
    NL,

    /**
     * Norwegian language.
     */
    NO,

    /**
     * Polish language.
     */
    PL,

    /**
     * Portuguese language.
     */
    PT,

    /**
     * Romanian language.
     */
    RO,

    /**
     * Russian language.
     */
    RU,

    /**
     * Swedish language.
     */
    SV,

    /**
     * Turkish language.
     */
    TR,

    /**
     * Ukrainian language.
     */
    UK,

    /**
     * Chinese language.
     */
    ZH;

    public static ParticipantLanguage fromString(String string) {
        return valueOf(string.toUpperCase());
    }

    @Override
    public String toString() {
        return super.toString().toLowerCase();
    }

}
