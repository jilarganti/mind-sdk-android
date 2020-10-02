package com.mind.api.sdk;

import org.webrtc.AudioTrack;

class MediaStreamAudioBuffer {

    private final AudioTrack track;

    MediaStreamAudioBuffer(AudioTrack track) {
        this.track = track;
    }

    AudioTrack getTrack() {
        return track;
    }

}
