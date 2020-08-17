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
     * milliseconds that have elapsed since 1 January 1970 00:00:00 UTC.
     *
     * @return The creation timestamp of the statistics.
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * Returns the instant round-trip time of the audio transmission. The instant round-trip time of the audio
     * transmission is a number of milliseconds it takes for audio packets to get from the Android device to Mind API
     * cloud plus a number of milliseconds it takes for audio packets to get from to Mind API to the Android device.
     *
     * @return The instant round-trip time of the audio transmission.
     */
    public int getRtt() {
        return rtt;
    }

    /**
     * Returns the instant bitrate of the audio transmission. The instant bitrate of the audio transmission is a number
     * of bits that were used for transmitting the latest second of the audio over the network.
     *
     * @return The instant bitrate of the audio transmission.
     */
    public int getBitrate() {
        return bitrate;
    }

    /**
     * Returns the instant delay of the audio transmission. The instant delay of the audio transmission is a number of
     * milliseconds that samples of the latest transmitted second of the audio stayed in the buffer of the Android
     * device before they were sent (in case of a local media stream) or after they were received (in case of a remote
     * media stream) over the network.
     *
     * @return The instant delay of the audio transmission.
     */
    public int getDelay() {
        return delay;
    }

    /**
     * Returns the instant loss rate of the audio transmission. The instant loss rate of the audio transmission is
     * percentage of the audio packets (i.e. a value from 0 to 100, inclusively) that were lost during the transmission
     * of the latest second of the audio over the network.
     *
     * @return The instant loss rate of the audio transmission.
     */
    public int getLosses() {
        return losses;
    }

    /**
     * Returns the instant volume level of the audio. The instant volume level of the audio is value between 0 and 100
     * inclusively, where 0 represents silence, 100 represents 0 dBov (maximum volume), and 50 represents approximately
     * 6 dB SPL (decibels of sound pressure level) change in the sound pressure level from 0 dBov.
     *
     * @return The instant volume level of the audio.
     */
    public int getLevel() {
        return level;
    }

    /**
     * Returns the instant sample rate of the audio. The instant sample rate of the audio is a number of audio samples
     * that were transmitted over the network during the latest second.
     *
     * @return The instant sample rate of the audio.
     */
    public int getRate() {
        return rate;
    }

    /**
     * Returns the total duration of audio transmission. The total duration of audio transmission is a number of
     * milliseconds during which the audio has been (or should have been) transmitted over the network. Thereby, the
     * total duration of audio transmission includes the {@link MediaStreamAudioStatistics#getTotalSilenceDuration
     * total duration of silence during audio transmission} as well.
     *
     * @return The total duration of audio transmission.
     */
    public long getTotalDuration() {
        return totalDuration;
    }

    /**
     * Returns the total recovery duration of the audio transmission. The total recovery duration of the audio
     * transmission is a number of milliseconds that were spent for recovering after failures occurred during the
     * transmission of the audio over the network.
     *
     * @return The total recovery duration of the audio transmission.
     */
    public long getTotalRecoveryDuration() {
        return totalRecoveryDuration;
    }

    /**
     * Returns the total duration of silence during the audio transmission. The total duration of silence during the
     * audio transmission is a number of milliseconds during which the audio should have been transmitted but it could
     * not because of network congestion or microphone malfunction. The total duration of silence during the audio
     * transmission includes the {@link MediaStreamAudioStatistics#getTotalRecoveryDuration total recovery duration of
     * the audio transmission} as well.
     *
     * @return The total duration of silence during the audio transmission.
     */
    public long getTotalSilenceDuration() {
        return totalSilenceDuration;
    }

    /**
     * Returns the list of all network transports that have ever been used for the audio transmission. The list is
     * sorted from newest to the oldest transport.
     *
     * @return The list of all network transports that have been used for the audio transmission.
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