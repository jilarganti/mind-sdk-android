package com.mind.api.sdk;

import org.webrtc.AudioTrack;

interface MediaStreamAudioConsumer {

    void onAudioTrack(AudioTrack audioTrack);

}
