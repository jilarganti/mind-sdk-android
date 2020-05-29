package com.mind.api.sdk;

/**
 * MediaStreamMode is used to {@link MediaStream#setMode(MediaStreamMode) determine} a set of tracks which {@link
 * MediaStream media stream} should transmit to its consumers. The mode can be used to disable and enable video- or/and
 * audio-track of the stream, but it can not be used to force the stream to transmit the track which the stream has
 * never had.
 */
public enum MediaStreamMode {

    AUDIO_AND_VIDEO,
    AUDIO_ONLY,
    VIDEO_ONLY,
    NONE;

    public static MediaStreamMode of(boolean streamingAudio, boolean streamingVideo) {
        return streamingAudio && streamingVideo ? AUDIO_AND_VIDEO :
               streamingAudio ? AUDIO_ONLY :
               streamingVideo ? VIDEO_ONLY : NONE;
    }

    public boolean isStreamingAudio() {
        return this == AUDIO_AND_VIDEO || this == AUDIO_ONLY;
    }

    public boolean isStreamingVideo() {
        return this == AUDIO_AND_VIDEO || this == VIDEO_ONLY;
    }

}
