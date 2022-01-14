package com.mind.api.sdk;

import org.webrtc.RtpTransceiver;

class WebRtcSubscription {

    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private MediaStream audioConsumer;
    private MediaStream videoConsumer;

    WebRtcSubscription() {}

    RtpTransceiver getAudioTransceiver() {
        return audioTransceiver;
    }

    void setAudioTransceiver(RtpTransceiver audioTransceiver) {
        this.audioTransceiver = audioTransceiver;
    }

    RtpTransceiver getVideoTransceiver() {
        return videoTransceiver;
    }

    void setVideoTransceiver(RtpTransceiver videoTransceiver) {
        this.videoTransceiver = videoTransceiver;
    }

    MediaStream getAudioConsumer() {
        return audioConsumer;
    }

    void setAudioConsumer(MediaStream audioConsumer) {
        this.audioConsumer = audioConsumer;
    }

    MediaStream getVideoConsumer() {
        return videoConsumer;
    }

    void setVideoConsumer(MediaStream videoConsumer) {
        this.videoConsumer = videoConsumer;
    }

}
