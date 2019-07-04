package com.mind.api.sdk;

import java.util.Objects;

/**
 * StreamingMode enumerates all available modes that the local participant can use to receive media streams of the
 * conference and remote participants. There are three streaming mode: `VIDEO_AND_AUDIO`, `VIDEO_ONLY` and `AUDIO_ONLY`.
 */
public class StreamingMode {

    /**
     * The `AUDIO_ONLY` streaming mode assumes that the local participant will receive `MediaStream` of the conference
     * or remote participant without video track.
     */
    public static final StreamingMode AUDIO_ONLY = new StreamingMode(false, true);

    /**
     * The `VIDEO_ONLY` streaming mode assumes that the local participant will receive `MediaStream` of the conference
     * or remote participant without audio track.
     */
    public static final StreamingMode VIDEO_ONLY = new StreamingMode(true, false);

    /**
     * The `VIDEO_AND_AUDIO` streaming mode assumes that the local participant want to receive `MediaStream` of the
     * conference or remote participant with audio and video tracks.
     */
    public static final StreamingMode VIDEO_AND_AUDIO = new StreamingMode(true, true);

    private final boolean video;
    private final boolean audio;

    public StreamingMode(boolean video, boolean audio) {
        this.video = video;
        this.audio = audio;
    }

    public boolean isVideo() {
        return video;
    }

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
