package com.mind.api.sdk;

import org.webrtc.VideoTrack;

interface MediaStreamVideoConsumer {

    void onVideoTrack(VideoTrack videoTrack);

}
