package com.mind.api.sdk;

public interface MediaStreamVideoSupplier {

    void addVideoConsumer(MediaStream consumer);
    void removeVideoConsumer(MediaStream consumer);

}
