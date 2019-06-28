package com.mind.api.sdk;

import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

public interface MediaStreamListener {

    void onAudioTrackReplaced(AudioTrack newAudioTrack, AudioTrack oldAudioTrack);
    void onVideoTrackReplaced(VideoTrack newVideoTrack, VideoTrack oldVideoTrack);

}
