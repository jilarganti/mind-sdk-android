package com.mind.api.sdk;

interface MediaStreamVideoConsumer {

    void onVideoBuffer(MediaStreamVideoBuffer videoBuffer, MediaStream supplier);

}
