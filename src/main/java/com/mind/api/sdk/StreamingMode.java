package com.mind.api.sdk;

import java.util.Objects;

/**
 * @deprecated Is not in use any more.
 */
@Deprecated
public class StreamingMode {

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public static final StreamingMode AUDIO_ONLY = new StreamingMode(false, true);

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public static final StreamingMode VIDEO_ONLY = new StreamingMode(true, false);

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public static final StreamingMode VIDEO_AND_AUDIO = new StreamingMode(true, true);

    private final boolean video;
    private final boolean audio;

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public StreamingMode(boolean video, boolean audio) {
        this.video = video;
        this.audio = audio;
    }

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public boolean isVideo() {
        return video;
    }

    /**
     * @deprecated Is not in use any more.
     */
    @Deprecated
    public boolean isAudio() {
        return audio;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) return true;
        if (object == null || getClass() != object.getClass()) return false;
        StreamingMode that = (StreamingMode) object;
        return video == that.video && audio == that.audio;
    }

    @Override
    public int hashCode() {
        return Objects.hash(video, audio);
    }

}
