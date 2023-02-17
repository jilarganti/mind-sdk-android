package com.mind.api.sdk;

class WebRtcPublication {

    private WebRtcTransceiver audioTransceiver;
    private WebRtcTransceiver videoTransceiver;
    private MediaStreamAudioBuffer audioBuffer;
    private MediaStreamVideoBuffer videoBuffer;
    private MediaStream stream;

    WebRtcPublication() {}

    WebRtcTransceiver getAudioTransceiver() {
        return audioTransceiver;
    }

    void setAudioTransceiver(WebRtcTransceiver audioTransceiver) {
        this.audioTransceiver = audioTransceiver;
    }

    WebRtcTransceiver getVideoTransceiver() {
        return videoTransceiver;
    }

    void setVideoTransceiver(WebRtcTransceiver videoTransceiver) {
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
