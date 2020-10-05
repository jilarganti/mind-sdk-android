package com.mind.api.sdk;

import org.webrtc.VideoTrack;

class MediaStreamVideoBuffer {

    private final VideoTrack track;
    private final boolean remote;

    MediaStreamVideoBuffer(VideoTrack track, boolean remote) {
        this.track = track;
        this.remote = remote;
    }

    VideoTrack getTrack() {
        return track;
    }

    public boolean isRemote() {
        return remote;
    }

}
