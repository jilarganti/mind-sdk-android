package com.mind.api.sdk;

public interface MediaStreamAudioSupplier {

    void addAudioConsumer(MediaStream consumer);
    void removeAudioConsumer(MediaStream consumer);

}
