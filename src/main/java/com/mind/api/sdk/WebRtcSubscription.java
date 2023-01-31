package com.mind.api.sdk;

import org.webrtc.MediaStreamTrack.MediaType;
import org.webrtc.RtpTransceiver;

class WebRtcSubscription {

    private final MediaType type;
    private RtpTransceiver transceiver;
    private MediaStream consumer;

    WebRtcSubscription(MediaType type) {
        this.type = type;
    }

    MediaType getType() {
        return type;
    }

    RtpTransceiver getTransceiver() {
        return transceiver;
    }

    void setTransceiver(RtpTransceiver transceiver) {
        this.transceiver = transceiver;
    }

    MediaStream getConsumer() {
        return consumer;
    }

    void setConsumer(MediaStream consumer) {
        this.consumer = consumer;
    }

}
