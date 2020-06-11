package com.mind.api.sdk;

import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Set;

public abstract class MediaStreamSupplier {

    private final Set<MediaStream> streams = new HashSet<>();

    private final boolean supplyingAudio;
    private final boolean supplyingVideo;

    MediaStreamSupplier(boolean supplyingAudio, boolean supplyingVideo) {
        this.supplyingAudio = supplyingAudio;
        this.supplyingVideo = supplyingVideo;
    }

    abstract void acquire();
    abstract void release();

    AudioTrack getAudioTrack() {
        throw new UnsupportedOperationException();
    }

    VideoTrack getVideoTrack() {
        throw new UnsupportedOperationException();
    }

    boolean isSupplyingAudio() {
        return supplyingAudio;
    }

    boolean isSupplyingVideo() {
        return supplyingVideo;
    }

    void addMediaStream(MediaStream stream) {
        if (streams.isEmpty()) {
            acquire();
        }
        if (streams.add(stream)) {
            if (supplyingAudio) {
                stream.setAudioTrack(getAudioTrack());
            }
            if (supplyingVideo) {
                stream.setVideoTrack(getVideoTrack());
            }
        }
    }

    void removeMediaStream(MediaStream stream) {
        if (streams.remove(stream)) {
            if (supplyingAudio) {
                stream.setAudioTrack(null);
            }
            if (supplyingVideo) {
                stream.setVideoTrack(null);
            }
        }
        if (streams.isEmpty()) {
            release();
        }
    }

    void fireAudioTrack(AudioTrack audioTrack) {
        for (MediaStream stream : streams) {
            stream.setAudioTrack(audioTrack);
        }
    }

    void fireVideoTrack(VideoTrack videoTrack) {
        for (MediaStream stream : streams) {
            stream.setVideoTrack(videoTrack);
        }
    }

}
