package com.mind.api.sdk;

import org.webrtc.RtpTransceiver;

class WebRtcTransmission {

    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private MediaStream audioConsumer;
    private MediaStream videoConsumer;

    WebRtcTransmission() {}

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

    public MediaStream getAudioConsumer() {
        return audioConsumer;
    }

    public void setAudioConsumer(MediaStream audioConsumer) {
        this.audioConsumer = audioConsumer;
    }

    public MediaStream getVideoConsumer() {
        return videoConsumer;
    }

    public void setVideoConsumer(MediaStream videoConsumer) {
        this.videoConsumer = videoConsumer;
    }

}
