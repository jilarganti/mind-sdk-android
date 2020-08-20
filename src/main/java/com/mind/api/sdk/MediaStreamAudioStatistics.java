package com.mind.api.sdk;

import androidx.annotation.AnyThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MediaStreamAudioStatistics class is used for representing audio statistics of a {@link MediaStream media stream}.
 * The statistics consists of instant and cumulative measures of the network connection which is currently used for
 * transmitting the audio. If no audio is transmitted at the moment or if the media stream does not have an audio (at
 * all or yet), the values of the cumulative measures do not change and the values of the instant measures are reset to
 * zeros, otherwise the values of all measures are updated about once a second. You can always get the latest audio
 * statistics for any media stream with a help of {@link MediaStream#getAudioStatistics() getAudioStatistics} method:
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
@AnyThread
public class MediaStreamAudioStatistics {

    private long timestamp;
    private int rtt;
    private int bitrate;
    private int delay;
    private int losses;

    private int level;
    private int rate;

    private long totalDuration;
    private long totalRecoveryDuration;
    private long totalSilenceDuration;

    private List<String> transports;

    MediaStreamAudioStatistics(long totalDuration, long totalRecoveryDuration, long totalSilenceDuration, List<String> transports) {
        this.timestamp = System.currentTimeMillis();
        this.totalDuration = totalDuration;
        this.totalRecoveryDuration = totalRecoveryDuration;
        this.totalSilenceDuration = totalSilenceDuration;
        this.transports = Collections.unmodifiableList(new ArrayList<>(transports));
    }

    /**
     * Returns the creation timestamp of the statistics. The creation timestamp of the statistics is the number of
     * milliseconds that have elapsed between 1 January 1970 00:00:00 UTC and the time at which the statistics was
     * created.
     *
     * @return The creation timestamp of the statistics.
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * Returns the instant round-trip time of the audio transmission. The instant round-trip time of the audio
     * transmission is an average sum of transmission delays (in milliseconds) of the network connection in both
     * directions (from the Android device to Mind API and vice versa) during the latest observed second.
     *
     * @return The instant round-trip time of the audio transmission.
     */
    public int getRtt() {
        return rtt;
    }

    /**
     * Returns the instant bitrate of the audio transmission. The instant bitrate of the audio transmission is a size
     * (in bits) of all audio packets that have been transmitted over the network connection during the latest observed
     * second.
     *
     * @return The instant bitrate of the audio transmission.
     */
    public int getBitrate() {
        return bitrate;
    }

    /**
     * Returns the instant delay of the audio transmission. The instant delay of the audio transmission is an average
     * number of milliseconds that audio samples have spent buffered locally (on the Android device) during the latest
     * observed second before (in case of sending a local media stream) or after (in case of receiving a remote media
     * stream) being transmitted over the network connection.
     *
     * @return The instant delay of the audio transmission.
     */
    public int getDelay() {
        return delay;
    }

    /**
     * Returns the instant loss rate of the audio transmission. The instant loss rate of the audio transmission is an
     * percentage (i.e. an integer between 0 and 100 inclusively) of audio packets that have been sent over the network
     * connection during the latest observed second but have not been received (i.e. have been lost).
     *
     * @return The instant loss rate of the audio transmission.
     */
    public int getLosses() {
        return losses;
    }

    /**
     * Returns the instant volume level of the audio transmission. The instant volume level of the audio transmission
     * is an average volume of samples that have been transmitted over the network connection during the latest
     * observed second. The volume is an integer between 0 and 100 inclusively, where 0 represents silence, 100
     * represents 0 dBov (maximum volume), and 50 represents approximately 6 dB of sound pressure level change in the
     * sound pressure level from 0 dBov.
     *
     * @return The instant volume level of the audio transmission.
     */
    public int getLevel() {
        return level;
    }

    /**
     * Returns the instant sample rate of the audio transmission. The instant sample rate of the audio transmission is
     * a number of audio samples that have been successfully transmitted over the network connection during the latest
     * observed second.
     *
     * @return The instant sample rate of the audio transmission.
     */
    public int getRate() {
        return rate;
    }

    /**
     * Returns the total duration of the audio transmission. The total duration of the audio transmission is a total
     * number of milliseconds during which the audio has been (or should have been) transmitted over the network
     * connection. It also includes the {@link MediaStreamAudioStatistics#getTotalSilenceDuration() total duration of
     * forced silence during the audio transmission}.
     *
     * @return The total duration of the audio transmission.
     */
    public long getTotalDuration() {
        return totalDuration;
    }

    /**
     * Returns the total recovery duration of the audio transmission. The total recovery duration of the audio
     * transmission is a number of milliseconds that have been spent on recovering the network connection which is used
     * for transmitting the audio.
     *
     * @return The total recovery duration of the audio transmission.
     */
    public long getTotalRecoveryDuration() {
        return totalRecoveryDuration;
    }

    /**
     * Returns the total duration of forced silence during the audio transmission. The total duration of forced silence
     * during the audio transmission is a total number of milliseconds during which the audio should have been
     * transmitted but could not because of network congestion or microphone malfunction. It also includes the {@link
     * MediaStreamAudioStatistics#getTotalRecoveryDuration() total recovery duration of the audio transmission}.
     *
     * @return The total duration of forced silence during the audio transmission.
     */
    public long getTotalSilenceDuration() {
        return totalSilenceDuration;
    }

    /**
     * Returns the list of all used transports for the audio transmission. A transport for the audio transmission is a
     * string which describes one of the network connections that have been used for transmitting the audio over the
     * network. The string includes a protocol and network addresses of the client and the server. The list is sorted
     * from the newest to the oldest transport, thereby, the currently used transport is always in the beginning of the
     * list.
     *
     * @return The list of all used transports for the audio transmission.
     */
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