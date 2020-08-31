package com.mind.api.sdk;

import androidx.annotation.MainThread;
import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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

    /**
     * @deprecated Use {@link MindSDK#createMediaStream(MediaStreamAudioSupplier, MediaStreamVideoSupplier)} instead.
     */
    @Deprecated
    public static MediaStream of(Microphone microphone, Camera camera) {
        return MindSDK.createMediaStream(microphone, camera);
    }

    private final Map<MediaStreamAudioConsumer, Double> audioConsumers = new HashMap<>();
    private final Set<MediaStreamVideoConsumer> videoConsumers = new HashSet<>();

    private final MediaStreamAudioSupplier audioSupplier;
    private final MediaStreamVideoSupplier videoSupplier;

    private AudioTrack audioTrack;
    private VideoTrack videoTrack;

    private MediaStreamAudioStatistics audioStatistics;
    private MediaStreamVideoStatistics videoStatistics;

    private boolean audioMuted;
    private boolean videoMuted;

    private MediaStreamMode mode;

    MediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        this.audioSupplier = audioSupplier;
        this.videoSupplier = videoSupplier;
        this.audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, 0, 0, 0, Collections.emptyList());
        this.videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Collections.emptyList());
        this.mode = MediaStreamMode.AUDIO_AND_VIDEO;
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

    /**
     * @deprecated
     */
    @Deprecated
    public MediaStreamMode getMode() {
        return mode;
    }

    /**
     * @deprecated Now SDK enables and disalbes tracks in all remote streams on its own automatically. To enable disable tracks in local streams you should use `acquire` and `release` methods of corresponding supplier.
     */
    @Deprecated
    public void setMode(MediaStreamMode mode) {
        if (this.mode != mode) {
            this.mode = mode;
            if (audioConsumers.size() > 0) {
                if (audioSupplier != null) {
                    if (mode.isStreamingAudio()) {
                        audioSupplier.addAudioConsumer(this);
                    } else {
                        audioSupplier.removeAudioConsumer(this);
                    }
                }
            }
            if (videoConsumers.size() > 0) {
                if (videoSupplier != null) {
                    if (mode.isStreamingVideo()) {
                        videoSupplier.addVideoConsumer(this);
                    } else {
                        videoSupplier.removeVideoConsumer(this);
                    }
                }
            }

        }
    }

    /**
     * @deprecated The corresponding {@link MediaStreamAudioSupplier} should control audio of the media stream instead.
     */
    @Deprecated
    public boolean isAudioMuted() {
        return audioMuted;
    }

    /**
     * @deprecated Use `release and `acquire` methods of corresponding {@link MediaStreamAudioSupplier} instead.
     */
    @Deprecated
    public void setAudioMuted(boolean audioMuted) {
        this.audioMuted = audioMuted;
        if (audioTrack != null) {
            audioTrack.setEnabled(!audioMuted);
        }
    }

    /**
     * @deprecated The corresponding {@link MediaStreamVideoSupplier} should control video of the media stream instead.
     */
    @Deprecated
    public boolean isVideoMuted() {
        return videoMuted;
    }

    /**
     * @deprecated Use `release and `acquire` methods of corresponding {@link MediaStreamVideoSupplier} instead.
     */
    @Deprecated
    public void setVideoMuted(boolean videoMuted) {
        this.videoMuted = videoMuted;
        if (videoTrack != null) {
            videoTrack.setEnabled(!videoMuted);
        }
    }

    /**
     * @deprecated There is no need to close MediaStream explicitly anymore because now it is closed automatically when the last consumer stops consuming the MediaStream.
     */
    @Deprecated
    public void close() {}

    void onAudioTrack(AudioTrack audioTrack) {
        if (this.audioTrack != audioTrack) {
            this.audioTrack = audioTrack;
            if (this.audioTrack != null) {
                this.audioTrack.setEnabled(!audioMuted);
                applyVolume();
            }
            for (MediaStreamAudioConsumer consumer : audioConsumers.keySet()) {
                consumer.onAudioTrack(audioTrack);
                if (audioTrack == null && consumer instanceof WebRtcPublication) {
                    this.resetAudioStatistics();
                }
            }
        }
    }

    void onVideoTrack(VideoTrack videoTrack) {
        if (this.videoTrack != videoTrack) {
            this.videoTrack = videoTrack;
            if (this.videoTrack != null) {
                this.videoTrack.setEnabled(!videoMuted);
            }
            for (MediaStreamVideoConsumer consumer : videoConsumers) {
                consumer.onVideoTrack(videoTrack);
                if (videoTrack == null && consumer instanceof WebRtcPublication) {
                    this.resetVideoStatistics();
                }
            }
        }
    }

    void onAudioStatistics(Object reporter, MediaStreamAudioStatistics audioStatistics) {
        if (reporter == audioSupplier || audioConsumers.containsKey(reporter)) {
            this.audioStatistics = audioStatistics;
        }
    }

    void onVideoStatistics(Object reporter, MediaStreamVideoStatistics videoStatistics) {
        if (reporter == videoSupplier || videoConsumers.contains(reporter)) {
            this.videoStatistics = videoStatistics;
        }
    }

    void addAudioConsumer(MediaStreamAudioConsumer consumer, double volume) {
        if (audioConsumers.put(consumer, volume) == null) {
            if (audioConsumers.size() == 1 && audioSupplier != null && mode.isStreamingAudio()) {
                audioSupplier.addAudioConsumer(this);
            } else {
                consumer.onAudioTrack(audioTrack);
            }
        }
        if (audioTrack != null) {
            applyVolume();
        }
    }

    void removeAudioConsumer(MediaStreamAudioConsumer consumer) {
        if (audioConsumers.remove(consumer) != null) {
            consumer.onAudioTrack(null);
            if (audioConsumers.isEmpty() && audioSupplier != null) {
                audioSupplier.removeAudioConsumer(this);
                if (this.audioSupplier instanceof WebRtcSubscription) {
                    this.resetAudioStatistics();
                }
            }
        }
    }

    void addVideoConsumer(MediaStreamVideoConsumer consumer) {
        if (videoConsumers.add(consumer)) {
            if (videoConsumers.size() == 1 && videoSupplier != null && mode.isStreamingVideo()) {
                videoSupplier.addVideoConsumer(this);
            } else {
                consumer.onVideoTrack(videoTrack);
            }
        }
    }

    void removeVideoConsumer(MediaStreamVideoConsumer consumer) {
        if (videoConsumers.remove(consumer)) {
            consumer.onVideoTrack(null);
            if (videoConsumers.isEmpty() && videoSupplier != null) {
                videoSupplier.removeVideoConsumer(this);
                if (this.videoSupplier instanceof WebRtcSubscription) {
                    this.resetVideoStatistics();
                }
            }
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
        audioTrack.setVolume(minVolume);
    }

}
