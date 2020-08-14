package com.mind.api.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MediaStreamAudioStatistics class is used for representing audio statistics of a {@link MediaStream media stream}.
 * The statistics includes a set of instant and cumulative measures of the stream's audio and of the network connection
 * which is currently used (or was used before) for streaming it. If the media stream is transmitted over the network
 * (e.g. if it is a remote media stream which is played with {@link Video} or {@link Audio} classes or if it is a local
 * media stream which {@link Me#setMediaStream(MediaStream) is streamed on behalf of the local participant}), its audio
 * statistic is updated about once a second, otherwise values of its cumulative measures do not change and values of
 * its instant measures are zeros. You can always get the latest audio statistics for any media stream with a help of
 * {@link MediaStream#getAudioStatistics() getAudioStatistics} method:
 *
 * <pre>
 * // We assume that microphone and camera have been already acquired
 * MediaStream myStream = MindSDK.createMediaStream(microphone, camera);
 * me.setMediaStream(myStream);
 * MediaStreamAudioStatistics myStreamAudioStatistics = myStream.getAudioStatistics();
 *
 * ...
 *
 * Video participantVideo = findViewById(R.id.participantVideo);
 * Participant participant = conference.getParticipantById("&lt;PARTICIPANT_ID&gt;");
 * if (participant != null) {
 *     MediaStream participantStream = participant.getMediaStream();
 *     participantVideo.setMediaStream(participantStream);
 *     MediaStreamAudioStatistics participantStreamAudioStatistics = participantStream.getAudioStatistics();
 * }
 *
 * ...
 *
 * Video conferenceVideo = findViewById(R.id.conferenceVideo);
 * MediaStream conferenceStream = conference.getMediaStream();
 * conferenceVideo.setMediaStream(conferenceStream);
 * MediaStreamAudioStatistics conferenceStreamAudioStatistics = conferenceStream.getAudioStatistics();
 * </pre>
 */
public class MediaStreamAudioStatistics {

    private long timestamp; // ms since 1 January 1970 00:00:00 UTC
    private int rtt; // ms
    private int bitrate; // bit/s
    private int delay; // ms
    private int losses; // [0,100]%

    private int level; // [0,100]%
    private int rate; // HZ

    private long totalDuration; // ms
    private long totalRecoveryDuration; // ms
    private long totalSilenceDuration; // ms

    private List<String> transports;

    MediaStreamAudioStatistics(long totalDuration, long totalRecoveryDuration, long totalSilenceDuration, List<String> transports) {
        this.timestamp = System.currentTimeMillis();
        this.totalDuration = totalDuration;
        this.totalRecoveryDuration = totalRecoveryDuration;
        this.totalSilenceDuration = totalSilenceDuration;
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

    public int getLevel() {
        return level;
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

    public long getTotalSilenceDuration() {
        return totalSilenceDuration;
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

    void setLevel(int level) {
        this.level = level;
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

    void setTotalSilenceDuration(long totalSilenceDuration) {
        this.totalSilenceDuration = totalSilenceDuration;
    }

    void setTransports(List<String> transports) {
        this.transports = Collections.unmodifiableList(new ArrayList<>(transports));
    }

}