package com.mind.api.sdk;

import org.webrtc.RtpTransceiver;

class WebRtcPublication {

    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private MediaStreamAudioBuffer audioBuffer;
    private MediaStreamVideoBuffer videoBuffer;
    private MediaStream stream;

    WebRtcPublication() {}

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

    public MediaStreamAudioBuffer getAudioBuffer() {
        return audioBuffer;
    }

    public void setAudioBuffer(MediaStreamAudioBuffer audioBuffer) {
        this.audioBuffer = audioBuffer;
    }

    public MediaStreamVideoBuffer getVideoBuffer() {
        return videoBuffer;
    }

    public void setVideoBuffer(MediaStreamVideoBuffer videoBuffer) {
        this.videoBuffer = videoBuffer;
    }

    public MediaStream getStream() {
        return stream;
    }

    public void setStream(MediaStream stream) {
        this.stream = stream;
    }

}
