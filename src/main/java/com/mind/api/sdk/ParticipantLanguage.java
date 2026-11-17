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
     * Afrikaans language.
     */
    AF,

    /**
     * Amharic language.
     */
    AM,

    /**
     * Arabic language.
     */
    AR,

    /**
     * Azerbaijani language.
     */
    AZ,

    /**
     * Belarusian language.
     */
    BE,

    /**
     * Bulgarian language.
     */
    BG,

    /**
     * Bengali language.
     */
    BN,

    /**
     * Catalan language.
     */
    CA,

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
     * Greek language.
     */
    EL,

    /**
     * English language.
     */
    EN,

    /**
     * Spanish language.
     */
    ES,

    /**
     * Estonian language.
     */
    ET,

    /**
     * Persian language.
     */
    FA,

    /**
     * Finnish language.
     */
    FI,

    /**
     * French language.
     */
    FR,

    /**
     * Galician language.
     */
    GL,

    /**
     * Gujarati language.
     */
    GU,

    /**
     * Hausa language.
     */
    HA,

    /**
     * Hebrew language.
     */
    HE,

    /**
     * Hindi language.
     */
    HI,

    /**
     * Croatian language.
     */
    HR,

    /**
     * Hungarian language.
     */
    HU,

    /**
     * Armenian language.
     */
    HY,

    /**
     * Indonesian language.
     */
    ID,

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
     * Javanese language.
     */
    JV,

    /**
     * Georgian language.
     */
    KA,

    /**
     * Kazakh language.
     */
    KK,

    /**
     * Khmer language.
     */
    KM,

    /**
     * Kannada language.
     */
    KN,

    /**
     * Korean language.
     */
    KO,

    /**
     * Lithuanian language.
     */
    LT,

    /**
     * Latvian language.
     */
    LV,

    /**
     * Macedonian language.
     */
    MK,

    /**
     * Malayalam language.
     */
    ML,

    /**
     * Mongolian language.
     */
    MN,

    /**
     * Marathi language.
     */
    MR,

    /**
     * Malay language.
     */
    MS,

    /**
     * Burmese language.
     */
    MY,

    /**
     * Nepali language.
     */
    NE,

    /**
     * Dutch language.
     */
    NL,

    /**
     * Norwegian language.
     */
    NO,

    /**
     * Punjabi language.
     */
    PA,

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
     * Sindhi language.
     */
    SD,

    /**
     * Slovak language.
     */
    SK,

    /**
     * Slovenian language.
     */
    SL,

    /**
     * Serbian language.
     */
    SR,

    /**
     * Swedish language.
     */
    SV,

    /**
     * Swahili language.
     */
    SW,

    /**
     * Telugu language.
     */
    TE,

    /**
     * Thai language.
     */
    TH,

    /**
     * Turkish language.
     */
    TR,

    /**
     * Ukrainian language.
     */
    UK,

    /**
     * Uzbek language.
     */
    UZ,

    /**
     * Vietnamese language.
     */
    VI,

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
