package com.mind.api.sdk;

import org.webrtc.VideoTrack;

class MediaStreamVideoBuffer {

    private final VideoTrack track;
    private final boolean remote;
    private final int bitrate;
    private final int adaptivity;
    private final double scale;

    MediaStreamVideoBuffer(VideoTrack track, boolean remote, int bitrate, int adaptivity, double scale) {
        this.track = track;
        this.remote = remote;
        this.bitrate = bitrate;
        this.adaptivity = adaptivity;
        this.scale = scale;
    }

    VideoTrack getTrack() {
        return track;
    }

    public boolean isRemote() {
        return remote;
    }

    public int getBitrate() {
        return bitrate;
    }

    public int getAdaptivity() {
        return adaptivity;
    }

    public double getScale() {
        return scale;
    }

}
