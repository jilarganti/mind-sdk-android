package com.mind.api.sdk;

import org.webrtc.VideoTrack;

class MediaStreamVideoBuffer {

    private final VideoTrack track;

    MediaStreamVideoBuffer(VideoTrack track) {
        this.track = track;
    }

    VideoTrack getTrack() {
        return track;
    }

}
