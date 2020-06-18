package com.mind.api.sdk;

/**
 * @deprecated
 */
@Deprecated
public enum MediaStreamMode {

    /**
     * @deprecated
     */
    @Deprecated
    AUDIO_AND_VIDEO,

    /**
     * @deprecated
     */
    @Deprecated
    AUDIO_ONLY,

    /**
     * @deprecated
     */
    @Deprecated
    VIDEO_ONLY,

    /**
     * @deprecated
     */
    @Deprecated
    NONE;

    /**
     * @deprecated
     */
    @Deprecated
    public static MediaStreamMode of(boolean streamingAudio, boolean streamingVideo) {
        return streamingAudio && streamingVideo ? AUDIO_AND_VIDEO :
               streamingAudio ? AUDIO_ONLY :
               streamingVideo ? VIDEO_ONLY : NONE;
    }

    /**
     * @deprecated
     */
    @Deprecated
    public boolean isStreamingAudio() {
        return this == AUDIO_AND_VIDEO || this == AUDIO_ONLY;
    }

    /**
     * @deprecated
     */
    @Deprecated
    public boolean isStreamingVideo() {
        return this == AUDIO_AND_VIDEO || this == VIDEO_ONLY;
    }

}
