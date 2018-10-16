package com.mind.api.sdk;

import java.io.Serializable;

/**
 * StreamingMode enumerates all available modes that the local participant can use to receive media streams of the
 * conference and remote participants. There are three streaming mode: `VIDEO_AND_AUDIO`, `VIDEO_ONLY` and `AUDIO_ONLY`.
 */

public class StreamingMode implements Serializable
{
//    public static final StreamingMode FULL_MUTED = new StreamingMode(false, false);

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

    private boolean video;
    private boolean audio;

    public StreamingMode(boolean video, boolean audio)
    {
        this.video = video;
        this.audio = audio;
    }

    public boolean isVideo()
    {
        return video;
    }

    public boolean isAudio()
    {
        return audio;
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        StreamingMode that = (StreamingMode) o;
        return audio == that.audio && video == that.video;
    }

    @Override
    public String toString()
    {
        return "StreamingMode{" + "video=" + video + ", audio=" + audio + '}';
    }
}
