package com.mind.api.sdk;

interface MediaStreamAudioConsumer {

    void onAudioBuffer(MediaStreamAudioBuffer audioBuffer, MediaStream supplier);

}
