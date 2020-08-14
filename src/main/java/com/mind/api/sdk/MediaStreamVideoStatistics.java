package com.mind.api.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MediaStreamVideoStatistics class is used for representing video statistics of a {@link MediaStream media stream}.
 * The statistics includes a set of instant and cumulative measures of the stream's video and of the network connection
 * which is currently used (or was used before) for streaming it. If the media stream is transmitted over the network
 * (e.g. if it is a remote media stream which is played with {@link Video} or {@link Audio} classes or if it is a local
 * media stream which {@link Me#setMediaStream(MediaStream) is streamed on behalf of the local participant}), its video
 * statistic is updated about once a second, otherwise values of its cumulative measures do not change and values of
 * its instant measures are zeros. You can always get the latest video statistics for any media stream with a help of
 * {@link MediaStream#getVideoStatistics() getVideoStatistics} method:
 *
 * <pre>
 * // We assume that microphone and camera have been already acquired
 * MediaStream myStream = MindSDK.createMediaStream(microphone, camera);
 * me.setMediaStream(myStream);
 * MediaStreamVideoStatistics myStreamVideoStatistics = myStream.getVideoStatistics();
 *
 * ...
 *
 * Video participantVideo = findViewById(R.id.participantVideo);
 * Participant participant = conference.getParticipantById("&lt;PARTICIPANT_ID&gt;");
 * if (participant != null) {
 *     MediaStream participantStream = participant.getMediaStream();
 *     participantVideo.setMediaStream(participantStream);
 *     MediaStreamVideoStatistics participantStreamVideoStatistics = participantStream.getVideoStatistics();
 * }
 *
 * ...
 *
 * Video conferenceVideo = findViewById(R.id.conferenceVideo);
 * MediaStream conferenceStream = conference.getMediaStream();
 * conferenceVideo.setMediaStream(conferenceStream);
 * MediaStreamVideoStatistics conferenceStreamVideoStatistics = conferenceStream.getVideoStatistics();
 * </pre>
 */
public class MediaStreamVideoStatistics {

    private long timestamp; // ms since 1 January 1970 00:00:00 UTC
    private int rtt; // ms
    private int bitrate; // bit/s
    private int delay; // ms
    private int losses; // [0,100]%

    private int width; // pixels
    private int height; // pixels
    private int rate; // HZ

    private long totalDuration; // ms
    private long totalRecoveryDuration; // ms
    private long totalFreezesDuration; // ms

    private List<String> transports;

    MediaStreamVideoStatistics(long totalDuration, long totalRecoveryDuration, long totalFreezesDuration, List<String> transports) {
        this.timestamp = System.currentTimeMillis();
        this.totalDuration = totalDuration;
        this.totalRecoveryDuration = totalRecoveryDuration;
        this.totalFreezesDuration = totalFreezesDuration;
        this.transports = Collections.unmodifiableList(new ArrayList<>(transports));
    }

    public long getTimestamp() {
        return timestamp;
    }

    public int getRtt() {
        return rtt;
    }

    public int getBitrate() {
        return bitrate;
    }

    public int getDelay() {
        return delay;
    }

    public int getLosses() {
        return losses;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getRate() {
        return rate;
    }

    public long getTotalDuration() {
        return totalDuration;
    }

    public long getTotalRecoveryDuration() {
        return totalRecoveryDuration;
    }

    public long getTotalFreezesDuration() {
        return totalFreezesDuration;
    }

    public List<String> getTransports() {
        return transports;
    }

    void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    void setRtt(int rtt) {
        this.rtt = rtt;
    }

    void setBitrate(int bitrate) {
        this.bitrate = bitrate;
    }

    void setDelay(double delay) {
        this.delay = Double.isNaN(delay) || Double.isInfinite(delay) ? 0 : (int) delay;
    }

    void setLosses(double losses) {
        this.losses = Double.isNaN(delay) || Double.isInfinite(losses) ? 0 : (int) Math.round(losses);
    }

    void setWidth(int width) {
        this.width = width;
    }

    void setHeight(int height) {
        this.height = height;
    }

    void setRate(int rate) {
        this.rate = rate;
    }

    void setTotalDuration(long totalDuration) {
        this.totalDuration = totalDuration;
    }

    void setTotalRecoveryDuration(long totalRecoveryDuration) {
        this.totalRecoveryDuration = totalRecoveryDuration;
    }

    void setTotalFreezesDuration(long totalFreezesDuration) {
        this.totalFreezesDuration = totalFreezesDuration;
    }

    void setTransports(List<String> transports) {
        this.transports = Collections.unmodifiableList(new ArrayList<>(transports));
    }

}