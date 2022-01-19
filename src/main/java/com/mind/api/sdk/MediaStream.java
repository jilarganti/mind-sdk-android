package com.mind.api.sdk;

import androidx.annotation.MainThread;
import org.webrtc.RTCStats;
import org.webrtc.RTCStatsReport;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * MediaStream class is used for representing audio/video content which participants can send and receive. It can
 * contain one audio and one video only. There are two types of media streams: local and remote. The distinction is
 * nominal — still there is only one class to represent both of them.
 * <p>
 * Local media streams are created explicitly with a help of {@link MindSDK#createMediaStream(MediaStreamAudioSupplier,
 * MediaStreamVideoSupplier) createMediaStream} method of {@link MindSDK} class. They can contains audio/video from
 * local suppliers only (such as {@link Microphone} and {@link Camera}). Local media streams are intended to be {@link
 * Me#setMediaStream(MediaStream) streamed on behalf of the local participant} only.
 * <p>
 * Remote media streams contain audio/video of remote participants or the conference. The primary and the secondary
 * media streams of any remote participant can be got with help of {@link Participant#getMediaStream() getMediaStream}
 * or {@link Participant#getSecondaryMediaStream() getSecondaryMediaStream} methods of {@link Participant} class,
 * respectively. The media stream of the conference can be got with {@link Conference#getMediaStream() getMediaStream}
 * method of {@link Conference} class.
 * <p>
 * Any media stream can be played with {@link Video} or {@link Audio} classes. Keep in mind that {@link Video} tries to
 * play (tries to consume) audio and video of the media stream, whereas {@link Audio} tries to play (tries to consumes)
 * audio only of the media stream. This means that if you want to play only audio of a remote media stream, it is
 * better to play it with {@link Audio} instead of playing it with invisible {@link Video} because the latter will
 * force underlying WebRTC connection to receive and decode both audio and video.
 *
 * <pre>
 * Video myVideo = findViewById(R.id.myVideo);
 * Video participantVideo = findViewById(R.id.participantVideo);
 *
 * Me me = conference.getMe();
 *
 * // We assume that microphone and camera have been already acquired or will be acquired later
 * MediaStream myStream = MindSDK.createMediaStream(microphone, camera);
 * me.setMediaStream(myStream);
 * myVideo.setMediaStream(myStream);
 *
 * Participant participant = conference.getParticipantById("&lt;PARTICIPANT_ID&gt;");
 * if (participant != null) {
 *     participantVideo.setMediaStream(participant.getMediaStream());
 * }
 *
 * ...
 *
 * Audio conferenceAudio = new Audio();
 * conferenceAudio.setMediaStream(conference.getMediaStream());
 * </pre>
 */
@MainThread
public class MediaStream {

    private final Map<MediaStreamAudioConsumer, Double> audioConsumers = new HashMap<>();
    private final Set<MediaStreamVideoConsumer> videoConsumers = new HashSet<>();

    private final String label;
    private MediaStreamAudioSupplier audioSupplier;
    private MediaStreamVideoSupplier videoSupplier;

    private MediaStreamAudioBuffer audioBuffer;
    private MediaStreamVideoBuffer videoBuffer;

    private MediaStreamAudioStatistics audioStatistics;
    private MediaStreamVideoStatistics videoStatistics;

    private int maxVideoBitrate;

    private Map<String, Long> oldStatistics;
    private long audioTotalDuration;
    private long audioTotalRecoveryDuration;
    private long audioTotalSilenceDuration;
    private long videoTotalDuration;
    private long videoTotalRecoveryDuration;
    private long videoTotalFreezesDuration;

    MediaStream(String label, MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        this.label = label;
        this.audioSupplier = audioSupplier;
        this.videoSupplier = videoSupplier;
        this.audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, 0, 0, 0, Collections.emptyList());
        this.videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Collections.emptyList());
        this.maxVideoBitrate = Integer.MAX_VALUE;
    }

    /**
     * Returns the current maximum video bitrate of the media stream. The maximum video bitrate of the media stream is
     * a number of bits which each second of stream's video should not exceed while being transmitting over the network.
     *
     * @return The current maximum video bitrate of the media stream.
     */
    public int getMaxVideoBitrate() {
        return maxVideoBitrate;
    }

    /**
     * Sets the maximum video bitrate of the media stream. The maximum video bitrate of the media stream is a number of
     * bits which each second of stream's video should not exceed while being transmitting over the network. This
     * method can be used for limiting the maximum video bitrate of any media stream, but the limiting effect depends
     * on the type of the media stream: setting the maximum video bitrate for a local media stream (the video of which
     * usually consist of multiple encodings) leads to filtering out (from the transmission) all the encodings which do
     * not fit into the limit (starting from the most voluminous one); setting the maximum video bitrate for a remote
     * media stream (the video of which always consists of only one encoding) leads to decreasing the maximum quality
     * of the transmitted video to make it fit into the limit. Though, this method cannot be used for stopping the
     * transmission of the stream's video completely — if the limit cannot be satisfied, the video in least voluminous
     * encoding (in case of local stream) or with the poorest quality (in case of remote stream) will be transmitted
     * anyway. By default the maximum video bitrate of any media stream is unlimited.
     *
     * @param maxVideoBitrate The maximum video bitrate of the media stream.
     */
    public void setMaxVideoBitrate(int maxVideoBitrate) {
        if (maxVideoBitrate <= 0) {
            throw new IllegalArgumentException("Can't change max video bitrate to `" + maxVideoBitrate + "`");
        }
        if (this.maxVideoBitrate != maxVideoBitrate) {
            this.maxVideoBitrate = maxVideoBitrate;
            if (videoConsumers.size() > 0 && videoSupplier != null) {
                videoSupplier.addVideoConsumer(this);
            }
        }
    }

    /**
     * Returns the latest {@link MediaStreamAudioStatistics audio statistics} of the media stream. The statistics
     * consists of instant and cumulative measures of the network connection which is currently used for transmitting
     * the audio of the media stream.
     *
     * @return The latest audio statistics of the media stream.
     */
    public MediaStreamAudioStatistics getAudioStatistics() {
        return audioStatistics;
    }

    /**
     * Returns the latest {@link MediaStreamVideoStatistics video statistics} of the media stream. The statistics
     * consists of instant and cumulative measures of the network connection which is currently used for transmitting
     * the video of the media stream.
     *
     * @return The latest video statistics of the media stream.
     */
    public MediaStreamVideoStatistics getVideoStatistics() {
        return videoStatistics;
    }

    String getLabel() {
        return label;
    }

    boolean hasAudioSupplier() {
        return audioSupplier != null;
    }

    void setAudioSupplier(MediaStreamAudioSupplier audioSupplier) {
        if (this.audioSupplier != audioSupplier) {
            if (audioConsumers.size() > 0) {
                if (this.audioSupplier != null) {
                    MediaStreamAudioSupplier oldAudioSupplier = this.audioSupplier;
                    this.audioSupplier = null;
                    oldAudioSupplier.removeAudioConsumer(this);
                }
                this.audioSupplier = audioSupplier;
                if (audioSupplier != null) {
                    audioSupplier.addAudioConsumer(this);
                } else {
                    resetAudioStatistics();
                }
            } else {
                this.audioSupplier = audioSupplier;
            }
        }
    }

    boolean hasVideoSupplier() {
        return videoSupplier != null;
    }

    void setVideoSupplier(MediaStreamVideoSupplier videoSupplier) {
        if (this.videoSupplier != videoSupplier) {
            if (videoConsumers.size() > 0) {
                if (this.videoSupplier != null) {
                    MediaStreamVideoSupplier oldVideoSupplier = this.videoSupplier;
                    this.videoSupplier = null;
                    oldVideoSupplier.removeVideoConsumer(this);
                }
                this.videoSupplier = videoSupplier;
                if (videoSupplier != null) {
                    videoSupplier.addVideoConsumer(this);
                } else {
                    resetVideoStatistics();
                }
            } else {
                this.videoSupplier = videoSupplier;
            }
        }
    }

    void onAudioBuffer(MediaStreamAudioBuffer audioBuffer) {
        if (this.audioBuffer != audioBuffer) {
            this.audioBuffer = audioBuffer;
            if (this.audioBuffer != null) {
                applyVolume();
            }
            for (MediaStreamAudioConsumer consumer : audioConsumers.keySet()) {
                consumer.onAudioBuffer(audioBuffer, this);
            }
        }
    }

    void onVideoBuffer(MediaStreamVideoBuffer videoBuffer) {
        if (this.videoBuffer != videoBuffer) {
            this.videoBuffer = videoBuffer;
            for (MediaStreamVideoConsumer consumer : videoConsumers) {
                consumer.onVideoBuffer(videoBuffer, this);
            }
        }
    }

    void onAudioStatistics(MediaStreamAudioStatistics audioStatistics) {
        this.audioStatistics = audioStatistics;
    }

    void onVideoStatistics(MediaStreamVideoStatistics videoStatistics) {
        this.videoStatistics = videoStatistics;
    }

    void addAudioConsumer(MediaStreamAudioConsumer consumer, double volume) {
        if (audioConsumers.put(consumer, volume) == null) {
            if (audioConsumers.size() == 1 && audioSupplier != null) {
                audioSupplier.addAudioConsumer(this);
            } else {
                consumer.onAudioBuffer(audioBuffer, this);
            }
        }
        if (audioBuffer != null) {
            applyVolume();
        }
    }

    void removeAudioConsumer(MediaStreamAudioConsumer consumer) {
        if (audioConsumers.remove(consumer) != null) {
            consumer.onAudioBuffer(null, this);
            if (audioConsumers.size() == 0 && audioSupplier != null) {
                audioSupplier.removeAudioConsumer(this);
                resetAudioStatistics();
            }
        }
    }

    void addVideoConsumer(MediaStreamVideoConsumer consumer) {
        if (videoConsumers.add(consumer)) {
            if (videoConsumers.size() == 1 && videoSupplier != null) {
                videoSupplier.addVideoConsumer(this);
            } else {
                consumer.onVideoBuffer(videoBuffer, this);
            }
        }
    }

    void removeVideoConsumer(MediaStreamVideoConsumer consumer) {
        if (videoConsumers.remove(consumer)) {
            consumer.onVideoBuffer(null, this);
            if (videoConsumers.size() == 0 && videoSupplier != null) {
                videoSupplier.removeVideoConsumer(this);
                resetVideoStatistics();
            }
        }
    }

    void resetStatistics() {
        oldStatistics = null;
        updateStatistics(null, null, null);
    }

    void updateStatistics(RTCStatsReport report, List<String> transports, Long failureTimestamp) {
        Map<String, Long> newStatistics = new HashMap<>();
        newStatistics.put("roundTripTime", 0L);
        newStatistics.put("audioBytesSent", 0L);
        newStatistics.put("audioBytesReceived", 0L);
        newStatistics.put("audioPacketsSent", 0L);
        newStatistics.put("audioPacketsReceived", 0L);
        newStatistics.put("audioPacketsLost", 0L);
        newStatistics.put("audioPacketSendDelay", 0L);
        newStatistics.put("audioJitterBufferDelay", 0L);
        newStatistics.put("audioJitterBufferEmittedCount", 0L);
        newStatistics.put("audioLevel", 0L);
        newStatistics.put("audioSamplesSent", 0L);
        newStatistics.put("audioSamplesPlayedOut", 0L);
        newStatistics.put("audioSilenceDuration", 0L);
        newStatistics.put("videoBytesSent", 0L);
        newStatistics.put("videoBytesReceived", 0L);
        newStatistics.put("videoPacketsSent", 0L);
        newStatistics.put("videoPacketsReceived", 0L);
        newStatistics.put("videoPacketsLost", 0L);
        newStatistics.put("videoPacketSendDelay", 0L);
        newStatistics.put("videoJitterBufferDelay", 0L);
        newStatistics.put("videoJitterBufferEmittedCount", 0L);
        newStatistics.put("videoWidth", 0L);
        newStatistics.put("videoHeight", 0L);
        newStatistics.put("videoFramesSent", 0L);
        newStatistics.put("videoFramesPlayedOut", 0L);
        if (oldStatistics == null) {
            long currentTimestamp = System.currentTimeMillis();
            newStatistics.put("timestamp", currentTimestamp);
            oldStatistics = newStatistics;
        } else {
            long currentTimestamp = System.currentTimeMillis();
            newStatistics.put("timestamp", currentTimestamp);
            if (report != null) {
                RTCStats selectedCandidatePair = null;
                RTCStats audioTrack = null;
                RTCStats videoTrack = null;
                RTCStats audioSource = null;
                RTCStats videoSource = null;
                RTCStats audioOutboundRtp = null;
                RTCStats videoOutboundRtp = null;
                RTCStats audioRemoteInboundRtp = null;
                RTCStats videoRemoteInboundRtp = null;
                RTCStats audioInboundRtp = null;
                RTCStats videoInboundRtp = null;
                for (RTCStats stats : report.getStatsMap().values()) {
                    switch (stats.getMembers().get("kind") + "-" + stats.getType()) {
                        case "null-transport":
                            if (stats.getMembers().containsKey("selectedCandidatePairId")) {
                                selectedCandidatePair = report.getStatsMap().get(stats.getMembers().get("selectedCandidatePairId"));
                            }
                            break;
                        case "audio-track":
                            if (audioBuffer != null && Objects.equals(audioBuffer.getTrack().id(), stats.getMembers().get("trackIdentifier"))) {
                                audioTrack = stats;
                            }
                            break;
                        case "video-track":
                            if (videoBuffer != null && Objects.equals(videoBuffer.getTrack().id(), stats.getMembers().get("trackIdentifier"))) {
                                videoTrack = stats;
                            }
                            break;
                        case "audio-media-source":
                            if (audioBuffer != null && Objects.equals(audioBuffer.getTrack().id(), stats.getMembers().get("trackIdentifier"))) {
                                audioSource = stats;
                            }
                            break;
                        case "video-media-source":
                            if (videoBuffer != null && Objects.equals(videoBuffer.getTrack().id(), stats.getMembers().get("trackIdentifier"))) {
                                videoSource = stats;
                            }
                            break;
                    }
                }
                for (RTCStats stats : report.getStatsMap().values()) {
                    switch (stats.getMembers().get("kind") + "-" + stats.getType()) {
                        case "audio-outbound-rtp":
                            if (audioBuffer != null && audioTrack != null && Objects.equals(audioTrack.getId(), stats.getMembers().get("trackId"))) {
                                audioOutboundRtp = stats;
                            }
                            break;
                        case "video-outbound-rtp":
                            if (videoBuffer != null && videoTrack != null && Objects.equals(videoTrack.getId(), stats.getMembers().get("trackId")) && Objects.equals(videoTrack.getMembers().get("frameWidth"), stats.getMembers().get("frameWidth")) && Objects.equals(videoTrack.getMembers().get("frameHeight"), stats.getMembers().get("frameHeight"))) {
                                videoOutboundRtp = stats;
                            }
                            break;
                    }
                }
                for (RTCStats stats : report.getStatsMap().values()) {
                    switch (stats.getMembers().get("kind") + "-" + stats.getType()) {
                        case "audio-remote-inbound-rtp":
                            if (audioBuffer != null && audioOutboundRtp != null && Objects.equals(audioOutboundRtp.getId(), stats.getMembers().get("localId"))) {
                                audioRemoteInboundRtp = stats;
                            }
                            break;
                        case "video-remote-inbound-rtp":
                            if (videoBuffer != null && videoOutboundRtp != null && Objects.equals(videoOutboundRtp.getId(), stats.getMembers().get("localId"))) {
                                videoRemoteInboundRtp = stats;
                            }
                            break;
                    }
                }
                for (RTCStats stats : report.getStatsMap().values()) {
                    switch (stats.getMembers().get("kind") + "-" + stats.getType()) {
                        case "audio-inbound-rtp":
                            if (audioBuffer != null && audioTrack != null && Objects.equals(audioTrack.getId(), stats.getMembers().get("trackId"))) {
                                audioInboundRtp = stats;
                            }
                            break;
                        case "video-inbound-rtp":
                            if (videoBuffer != null && videoTrack != null && Objects.equals(videoTrack.getId(), stats.getMembers().get("trackId")) && Objects.equals(videoTrack.getMembers().get("frameWidth"), stats.getMembers().get("frameWidth")) && Objects.equals(videoTrack.getMembers().get("frameHeight"), stats.getMembers().get("frameHeight"))) {
                                videoInboundRtp = stats;
                            }
                            break;
                    }
                }
                if (selectedCandidatePair != null) {
                    newStatistics.put("roundTripTime", (long) (((Number) selectedCandidatePair.getMembers().get("currentRoundTripTime")).doubleValue() * 1000));
                }
                if (Objects.equals(label, "local")) { // FIXME: We should use more robust approach for detecting local media streams
                    if (audioOutboundRtp != null) {
                        newStatistics.put("audioBytesSent", ((Number) audioOutboundRtp.getMembers().get("bytesSent")).longValue());
                        newStatistics.put("audioPacketSendDelay", 0L); // TODO: Replace with `totalPacketSendDelay` when it is added
                        newStatistics.put("audioPacketsSent", ((Number) audioOutboundRtp.getMembers().get("packetsSent")).longValue());
                    }
                    if (audioRemoteInboundRtp != null) {
                        newStatistics.put("audioPacketsLost", (long) ((Number) audioRemoteInboundRtp.getMembers().get("packetsLost")).intValue());
                    }
                    if (audioSource != null) {
                        if (audioSource.getMembers().containsKey("audioLevel")) { // FIXME: During recovery `audioSource` might have no `audioLevel` property
                            newStatistics.put("audioLevel", (long) (((Number) audioSource.getMembers().get("audioLevel")).doubleValue() * 100));
                        }
                        if (audioSource.getMembers().containsKey("totalSamplesDuration")) { // FIXME: During recovery `audioSource` might have no `totalSamplesDuration` property
                            newStatistics.put("audioSamplesSent", (long) (((Number) audioSource.getMembers().get("totalSamplesDuration")).doubleValue() * 48000));
                        }
                    }
                    if (videoOutboundRtp != null) {
                        newStatistics.put("videoBytesSent", ((Number) videoOutboundRtp.getMembers().get("bytesSent")).longValue());
                        newStatistics.put("videoPacketSendDelay", (long) (((Number) videoOutboundRtp.getMembers().get("totalPacketSendDelay")).doubleValue() * 1000));
                        newStatistics.put("videoPacketsSent", ((Number) videoOutboundRtp.getMembers().get("packetsSent")).longValue());
                    }
                    if (videoRemoteInboundRtp != null) {
                        newStatistics.put("videoPacketsLost", (long) ((Number) videoRemoteInboundRtp.getMembers().get("packetsLost")).intValue());
                    }
                    if (videoTrack != null) {
                        if (videoTrack.getMembers().containsKey("frameWidth")) {
                            newStatistics.put("videoWidth", (long) ((Number) videoTrack.getMembers().get("frameWidth")).intValue());
                        }
                        if (videoTrack.getMembers().containsKey("frameHeight")) {
                            newStatistics.put("videoHeight", (long) ((Number) videoTrack.getMembers().get("frameHeight")).intValue());
                        }
                        newStatistics.put("videoFramesSent", ((Number) videoTrack.getMembers().get("framesSent")).longValue());
                    }
                } else {
                    if (audioInboundRtp != null) {
                        newStatistics.put("audioBytesReceived", ((Number) audioInboundRtp.getMembers().get("bytesReceived")).longValue());
                        newStatistics.put("audioPacketsReceived", ((Number) audioInboundRtp.getMembers().get("packetsReceived")).longValue());
                        newStatistics.put("audioPacketsLost", (long) ((Number) audioInboundRtp.getMembers().get("packetsLost")).intValue());
                    }
                    if (audioTrack != null) {
                        newStatistics.put("audioJitterBufferDelay", (long) (((Number) audioTrack.getMembers().get("jitterBufferDelay")).doubleValue() * 1000));
                        newStatistics.put("audioJitterBufferEmittedCount", ((Number) audioTrack.getMembers().get("jitterBufferEmittedCount")).longValue());
                        newStatistics.put("audioLevel", (long) (((Number) audioTrack.getMembers().get("audioLevel")).doubleValue() * 100));
                        newStatistics.put("audioSamplesPlayedOut", ((Number) audioTrack.getMembers().get("totalSamplesReceived")).longValue() - ((Number) audioTrack.getMembers().get("concealedSamples")).longValue());
                        newStatistics.put("audioSilenceDuration", ((Number) audioTrack.getMembers().get("silentConcealedSamples")).longValue() / 48);
                    }
                    if (videoInboundRtp != null) {
                        newStatistics.put("videoBytesReceived", ((Number) videoInboundRtp.getMembers().get("bytesReceived")).longValue());
                        newStatistics.put("videoPacketsReceived", ((Number) videoInboundRtp.getMembers().get("packetsReceived")).longValue());
                        newStatistics.put("videoPacketsLost", (long) ((Number) videoInboundRtp.getMembers().get("packetsLost")).intValue());
                    }
                    if (videoTrack != null) {
                        newStatistics.put("videoJitterBufferDelay", (long) (((Number) videoTrack.getMembers().get("jitterBufferDelay")).doubleValue() * 1000));
                        newStatistics.put("videoJitterBufferEmittedCount", ((Number) videoTrack.getMembers().get("jitterBufferEmittedCount")).longValue());
                        if (videoTrack.getMembers().containsKey("frameWidth")) {
                            newStatistics.put("videoWidth", (long) ((Number) videoTrack.getMembers().get("frameWidth")).intValue());
                        }
                        if (videoTrack.getMembers().containsKey("frameHeight")) {
                            newStatistics.put("videoHeight", (long) ((Number) videoTrack.getMembers().get("frameHeight")).intValue());
                        }
                        newStatistics.put("videoFramesPlayedOut", ((Number) videoTrack.getMembers().get("framesReceived")).longValue() - ((Number) videoTrack.getMembers().get("framesDropped")).longValue());
                    }
                }
            }
            double dT = (newStatistics.get("timestamp") - oldStatistics.get("timestamp")) / 1000.0;
            MediaStreamAudioStatistics audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, audioTotalDuration, audioTotalRecoveryDuration, audioTotalSilenceDuration, transports);
            MediaStreamVideoStatistics videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, videoTotalDuration, videoTotalRecoveryDuration, videoTotalFreezesDuration, transports);
            if (audioBuffer != null) {
                audioTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                if (failureTimestamp != null) {
                    audioTotalRecoveryDuration += currentTimestamp - Math.max(failureTimestamp, oldStatistics.get("timestamp"));
                }
                if (Objects.equals(label, "local")) { // FIXME: We should use more robust approach for detecting local media streams
                    audioStatistics = new MediaStreamAudioStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                     (newStatistics.get("audioBytesSent") - oldStatistics.get("audioBytesSent")) * 8.0 / dT,
                                                                     (newStatistics.get("audioPacketSendDelay") - oldStatistics.get("audioPacketSendDelay")) * 1.0 / (newStatistics.get("audioPacketsSent") - oldStatistics.get("audioPacketsSent")),
                                                                     (newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")) * 100.0 / (newStatistics.get("audioPacketsSent") - oldStatistics.get("audioPacketsSent") + newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")),
                                                                     newStatistics.get("audioLevel").intValue(),
                                                                     (newStatistics.get("audioSamplesSent") - oldStatistics.get("audioSamplesSent")) / dT,
                                                                     audioTotalDuration,
                                                                     audioTotalRecoveryDuration,
                                                                     0,
                                                                     transports);
                } else {
                    long audioSilenceDuration = newStatistics.get("audioSilenceDuration") - oldStatistics.get("audioSilenceDuration");
                    if (audioSilenceDuration > 100) {
                        audioTotalSilenceDuration += audioSilenceDuration;
                    }
                    audioStatistics = new MediaStreamAudioStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                     (newStatistics.get("audioBytesReceived") - oldStatistics.get("audioBytesReceived")) * 8.0 / dT,
                                                                     (newStatistics.get("audioJitterBufferDelay") - oldStatistics.get("audioJitterBufferDelay")) * 1.0 / (newStatistics.get("audioJitterBufferEmittedCount") - oldStatistics.get("audioJitterBufferEmittedCount")),
                                                                     (newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")) * 100.0 / (newStatistics.get("audioPacketsReceived") - oldStatistics.get("audioPacketsReceived") + newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")),
                                                                     newStatistics.get("audioLevel").intValue(),
                                                                     (newStatistics.get("audioSamplesPlayedOut") - oldStatistics.get("audioSamplesPlayedOut")) / dT,
                                                                     audioTotalDuration,
                                                                     audioTotalRecoveryDuration,
                                                                     audioTotalSilenceDuration,
                                                                     transports);

                }
            }
            if (videoBuffer != null) {
                videoTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                if (failureTimestamp != null) {
                    videoTotalRecoveryDuration += currentTimestamp - Math.max(failureTimestamp, oldStatistics.get("timestamp"));
                }
                if (Objects.equals(label, "local")) {  // FIXME: We should use more robust approach for detecting local media streams
                    double videoRate = (newStatistics.get("videoFramesSent") - oldStatistics.get("videoFramesSent")) / dT;
                    videoStatistics = new MediaStreamVideoStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                     (newStatistics.get("videoBytesSent") - oldStatistics.get("videoBytesSent")) * 8.0 / dT,
                                                                     (newStatistics.get("videoPacketSendDelay") - oldStatistics.get("videoPacketSendDelay")) * 1.0 / (newStatistics.get("videoPacketsSent") - oldStatistics.get("videoPacketsSent")),
                                                                     (newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")) * 100.0 / (newStatistics.get("videoPacketsSent") - oldStatistics.get("videoPacketsSent") + newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")),
                                                                     newStatistics.get("videoWidth").intValue(),
                                                                     newStatistics.get("videoHeight").intValue(),
                                                                     videoRate,
                                                                     videoTotalDuration,
                                                                     videoTotalRecoveryDuration,
                                                                     0,
                                                                     transports);
                } else {
                    double videoRate = (newStatistics.get("videoFramesPlayedOut") - oldStatistics.get("videoFramesPlayedOut")) / dT;
                    if (videoRate < 1) {
                        videoTotalFreezesDuration += currentTimestamp - oldStatistics.get("timestamp");
                    }
                    videoStatistics = new MediaStreamVideoStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                     (newStatistics.get("videoBytesReceived") - oldStatistics.get("videoBytesReceived")) * 8.0 / dT,
                                                                     (newStatistics.get("videoJitterBufferDelay") - oldStatistics.get("videoJitterBufferDelay")) * 1.0 / (newStatistics.get("videoJitterBufferEmittedCount") - oldStatistics.get("videoJitterBufferEmittedCount")),
                                                                     (newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")) * 100.0 / (newStatistics.get("videoPacketsReceived") - oldStatistics.get("videoPacketsReceived") + newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")),
                                                                     newStatistics.get("videoWidth").intValue(),
                                                                     newStatistics.get("videoHeight").intValue(),
                                                                     videoRate,
                                                                     videoTotalDuration,
                                                                     videoTotalRecoveryDuration,
                                                                     videoTotalFreezesDuration,
                                                                     transports);
                }
            }
            if (audioSupplier != null && audioConsumers.size() > 0) {
                onAudioStatistics(audioStatistics);
            }
            if (videoSupplier != null && videoConsumers.size() > 0) {
                onVideoStatistics(videoStatistics);
            }
            oldStatistics = newStatistics;
        }
    }

    private void resetAudioStatistics() {
        this.audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0,
                                                              this.audioStatistics.getTotalDuration(),
                                                              this.audioStatistics.getTotalRecoveryDuration(),
                                                              this.audioStatistics.getTotalSilenceDuration(),
                                                              this.audioStatistics.getTransports());
    }

    private void resetVideoStatistics() {
        this.videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0,
                                                              this.videoStatistics.getTotalDuration(),
                                                              this.videoStatistics.getTotalRecoveryDuration(),
                                                              this.videoStatistics.getTotalFreezesDuration(),
                                                              this.videoStatistics.getTransports());
    }

    private void applyVolume() {
        double minVolume = 1.0;
        for (double volume : audioConsumers.values()) {
            if (volume < minVolume) {
                minVolume = volume;
            }
        }
        audioBuffer.getTrack().setVolume(minVolume);
    }

}
