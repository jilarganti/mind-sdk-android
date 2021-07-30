package com.mind.api.sdk;

import android.os.AsyncTask;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.MainThread;
import com.mind.api.sdk.MindSDK.PeerConnection;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.AudioTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection.PeerConnectionState;
import org.webrtc.RTCStats;
import org.webrtc.RTCStatsReport;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.VideoTrack;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@MainThread
class WebRtcSubscription implements MediaStreamAudioSupplier, MediaStreamVideoSupplier {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: all methods of `session` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceSession session;

    private final String subscribeURI;
    private boolean audioEnabled;
    private boolean videoEnabled;
    private MediaStream audioConsumer;
    private MediaStream videoConsumer;
    private PeerConnection pc; // Thread-Safety: accessed on the background treadh and on the main thread
    private boolean negotiating;
    private Future<?> recoveryFuture;
    private int recoveryDelay;
    private Long recoveryStartTimestamp;
    private Future<?> httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private boolean destroyed;

    private int maxVideoBitrate;

    private Future<?> statisticsUpdatingFuture;
    private Map<String, Long> oldStatistics;
    private long audioTotalDuration;
    private long audioTotalRecoveryDuration;
    private long audioTotalSilenceDuration;
    private long videoTotalDuration;
    private long videoTotalRecoveryDuration;
    private long videoTotalFreezesDuration;
    private final LinkedList<String> transports;

    WebRtcSubscription(ConferenceSession session, String mediaURI, boolean audioEnabled, boolean videoEnabled) {
        this.session = session;
        this.subscribeURI = mediaURI + "/subscribe";
        this.audioEnabled = audioEnabled;
        this.videoEnabled = videoEnabled;
        this.maxVideoBitrate = Integer.MAX_VALUE;
        this.audioTotalDuration = 0;
        this.audioTotalRecoveryDuration = 0;
        this.audioTotalSilenceDuration = 0;
        this.videoTotalDuration = 0;
        this.videoTotalRecoveryDuration = 0;
        this.videoTotalFreezesDuration = 0;
        this.transports = new LinkedList<>();
    }

    boolean isReceivingAudio() {
        return audioTransceiver != null && audioTransceiver.getDirection() == RtpTransceiver.RtpTransceiverDirection.RECV_ONLY;
    }

    boolean isReceivingVideo() {
        return videoTransceiver != null && videoTransceiver.getDirection() == RtpTransceiver.RtpTransceiverDirection.RECV_ONLY;
    }

    boolean isAudioEnabled() {
        return audioEnabled;
    }

    void setAudioEnabled(boolean audioEnabled) {
        if (this.audioEnabled != audioEnabled) {
            this.audioEnabled = audioEnabled;
            if (audioConsumer != null && audioEnabled || videoConsumer != null && videoEnabled) {
                acquire();
            } else {
                release();
            }
        }
    }

    boolean isVideoEnabled() {
        return videoEnabled;
    }

    void setVideoEnabled(boolean videoEnabled) {
        if (this.videoEnabled != videoEnabled) {
            this.videoEnabled = videoEnabled;
            if (audioConsumer != null && audioEnabled || videoConsumer != null && videoEnabled) {
                acquire();
            } else {
                release();
            }
        }
    }

    void destroy() {
        destroyed = true;
        release();
        audioConsumer = null;
        videoConsumer = null;
        maxVideoBitrate = Integer.MAX_VALUE;
        audioTotalDuration = 0;
        audioTotalRecoveryDuration = 0;
        audioTotalSilenceDuration = 0;
        videoTotalDuration = 0;
        videoTotalRecoveryDuration = 0;
        videoTotalFreezesDuration = 0;
        transports.clear();
    }

    @Override
    public void addAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            audioConsumer = consumer;
            if (isReceivingAudio()) {
                consumer.onAudioBuffer(new MediaStreamAudioBuffer((AudioTrack) audioTransceiver.getReceiver().track(), true));
            } else {
                if (audioEnabled) {
                    acquire();
                } else {
                    consumer.onAudioBuffer(null);
                }
            }
        }
    }

    @Override
    public void removeAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            if (audioConsumer == consumer) {
                audioConsumer = null;
                consumer.onAudioBuffer(null);
                if (audioEnabled) {
                    if (videoEnabled && videoConsumer != null) {
                        acquire();
                    } else {
                        release();
                    }
                }
            }
        }
    }

    @Override
    public void addVideoConsumer(MediaStream consumer) {
        if (!destroyed) {
            videoConsumer = consumer;
            if (isReceivingVideo()) {
                if (maxVideoBitrate != consumer.getMaxVideoBitrate()) {
                    pc.onRenegotiationNeeded();
                }
                consumer.onVideoBuffer(new MediaStreamVideoBuffer((VideoTrack) videoTransceiver.getReceiver().track(), true, Integer.MAX_VALUE, 1, 1.0));
            } else {
                if (videoEnabled) {
                    acquire();
                } else {
                    consumer.onVideoBuffer(null);
                }
            }
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (!destroyed) {
            if (videoConsumer == consumer) {
                videoConsumer = null;
                consumer.onVideoBuffer(null);
                if (videoEnabled) {
                    if (audioEnabled && audioConsumer != null) {
                        acquire();
                    } else {
                        release();
                    }
                }
            }
        }
    }

    private void acquire() {
        Consumer<Throwable> recover = (exception) -> {
            Log.w(LOGGER_TAG, "WebRTC subscription to `" + subscribeURI + "` will be recovered in " + recoveryDelay + " seconds after a failure", exception);
            abort();
            if (recoveryStartTimestamp == null) {
                recoveryStartTimestamp = System.currentTimeMillis();
            }
            recoveryFuture = session.scheduleOnMainThread(this::acquire, recoveryDelay, TimeUnit.SECONDS);
            recoveryDelay = Math.min(recoveryDelay + 1, 10);
        };
        try {
            if (pc == null) {
                final AtomicReference<PeerConnection> PC = new AtomicReference<>();
                pc = new PeerConnection() {

                    @Override
                    public void onConnectionChange(PeerConnectionState connectionState) {
                        session.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                switch (connectionState) {
                                    case CONNECTED:
                                        recoveryDelay = 0;
                                        if (recoveryStartTimestamp != null) {
                                            long dT = System.currentTimeMillis() - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                                            if (isReceivingAudio()) {
                                                audioTotalRecoveryDuration += dT;
                                            }
                                            if (isReceivingVideo()) {
                                                videoTotalRecoveryDuration += dT;
                                            }
                                            recoveryStartTimestamp = null;
                                        }
                                        break;
                                    case FAILED:
                                        recover.accept(new RuntimeException("Connection failed"));
                                        break;
                                }
                            }
                        });
                    }

                    @Override
                    public void onRenegotiationNeeded() {
                        session.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                if (!negotiating) {
                                    negotiating = true;
                                    pc.createOffer(new SdpObserver() {

                                        @Override
                                        public void onCreateSuccess(SessionDescription description) {
                                            session.executeOnMainThread(() -> {
                                                AsyncTask.execute(() -> {
                                                    if (pc == PC.get()) {
                                                        pc.setLocalDescription(this, description);
                                                    }
                                                });
                                            });
                                        }

                                        @Override
                                        public void onSetSuccess() {
                                            session.executeOnMainThread(() -> {
                                                if (pc == PC.get()) {
                                                    try {
                                                        String localSdp = pc.getLocalDescription().description;
                                                        JSONObject requestDTO = new JSONObject().put("sdp", fixLocalSdp(localSdp));
                                                        session.newHttpPost(subscribeURI, requestDTO, httpPost -> WebRtcSubscription.this.httpPost = httpPost).thenAccept((responseDTO) -> {
                                                            AsyncTask.execute(() -> {
                                                                if (pc == PC.get()) {
                                                                    try {
                                                                        SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, fixRemoteSdp(responseDTO.getString("sdp"), localSdp));
                                                                        pc.setRemoteDescription(new SdpObserver() {

                                                                            @Override
                                                                            public void onCreateSuccess(SessionDescription description) {}

                                                                            @Override
                                                                            public void onSetSuccess() {
                                                                                session.executeOnMainThread(() -> {
                                                                                    if (pc == PC.get()) {
                                                                                        negotiating = false;
                                                                                        if (maxVideoBitrate != (videoConsumer != null ? videoConsumer.getMaxVideoBitrate() : Integer.MAX_VALUE)) {
                                                                                            pc.onRenegotiationNeeded();
                                                                                        }
                                                                                    }
                                                                                });
                                                                            }

                                                                            @Override
                                                                            public void onCreateFailure(String error) {
                                                                                session.executeOnMainThread(() -> {
                                                                                    if (pc == PC.get()) {
                                                                                        recover.accept(new RuntimeException("Can't create remote session description: " + error));
                                                                                    }
                                                                                });
                                                                            }

                                                                            @Override
                                                                            public void onSetFailure(String error) {
                                                                                session.executeOnMainThread(() -> {
                                                                                    if (pc == PC.get()) {
                                                                                        recover.accept(new RuntimeException("Can't set remote session description: " + error));
                                                                                    }
                                                                                });
                                                                            }

                                                                        }, description);
                                                                    } catch (Exception exception) {
                                                                        session.executeOnMainThread(() -> {
                                                                            recover.accept(exception);
                                                                        });
                                                                    }
                                                                }

                                                            });
                                                        }).exceptionally((exception) -> {
                                                            if (pc == PC.get()) {
                                                                recover.accept(exception);
                                                            }
                                                            return null;
                                                        });
                                                    } catch (JSONException exception) {
                                                        recover.accept(exception);
                                                    }
                                                }
                                            });
                                        }

                                        @Override
                                        public void onCreateFailure(String error) {
                                            session.executeOnMainThread(() -> {
                                                if (pc == PC.get()) {
                                                    recover.accept(new RuntimeException("Can't create local session description: " + error));
                                                }
                                            });
                                        }

                                        @Override
                                        public void onSetFailure(String error) {
                                            session.executeOnMainThread(() -> {
                                                if (pc == PC.get()) {
                                                    recover.accept(new RuntimeException("Can't set local session description: " + error));
                                                }
                                            });
                                        }

                                    }, new MediaConstraints());
                                }
                            }
                        });
                    }

                };
                PC.set(pc);
                audioTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                videoTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                if (statisticsUpdatingFuture == null) {
                    oldStatistics = null;
                    updateStatistics();
                    statisticsUpdatingFuture = session.scheduleOnMainThreadWithFixedDelay(this::updateStatistics, 1, TimeUnit.SECONDS);
                }
            }
            if (audioConsumer != null && audioEnabled) {
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                fireAudioBuffer(new MediaStreamAudioBuffer((AudioTrack) audioTransceiver.getReceiver().track(), true));
            } else {
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                fireAudioBuffer(null);
            }
            if (videoConsumer != null && videoEnabled) {
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                fireVideoBuffer(new MediaStreamVideoBuffer((VideoTrack) videoTransceiver.getReceiver().track(), true, Integer.MAX_VALUE, 1, 1.0));
            } else {
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                fireVideoBuffer(null);
            }
        } catch (Exception exception) {
            recover.accept(exception);
        }
    }

    private void release() {
        abort();
        if (statisticsUpdatingFuture != null) {
            statisticsUpdatingFuture.cancel(false);
            statisticsUpdatingFuture = null;
        }
        recoveryDelay = 0;
        recoveryStartTimestamp = null;
    }

    private void fireAudioBuffer(MediaStreamAudioBuffer audioBuffer) {
        if (audioConsumer != null) {
            audioConsumer.onAudioBuffer(audioBuffer);
        }
    }

    private void fireVideoBuffer(MediaStreamVideoBuffer videoBuffer) {
        if (videoConsumer != null) {
            videoConsumer.onVideoBuffer(videoBuffer);
        }
    }

    private void abort() {
        fireAudioBuffer(null);
        fireVideoBuffer(null);
        negotiating = false;
        if (pc != null) {
            PeerConnection pc = this.pc;
            AsyncTask.execute(pc::dispose); // We dispose PeerConnection on the background thread (i.e. out of the main thread) because it the disposing could take significant amount of time (several hundreds ms).
            this.pc = null;
            audioTransceiver = null;
            videoTransceiver = null;
        }
        if (httpPost != null) {
            httpPost.cancel(true);
            httpPost = null;
        }
        if (recoveryFuture != null) {
            recoveryFuture.cancel(false);
            recoveryFuture = null;
        }
        if (oldStatistics != null) {
            oldStatistics = null;
            updateStatistics();
        }
    }

    private void updateStatistics() {
        Map<String, Long> newStatistics = new HashMap<>();
        newStatistics.put("roundTripTime", 0L);
        newStatistics.put("audioBytesReceived", 0L);
        newStatistics.put("audioJitterBufferDelay", 0L);
        newStatistics.put("audioJitterBufferEmittedCount", 0L);
        newStatistics.put("audioPacketsReceived", 0L);
        newStatistics.put("audioPacketsLost", 0L);
        newStatistics.put("audioLevel", 0L);
        newStatistics.put("audioSamplesPlayedOut", 0L);
        newStatistics.put("audioSilenceDuration", 0L);
        newStatistics.put("videoBytesReceived", 0L);
        newStatistics.put("videoJitterBufferDelay", 0L);
        newStatistics.put("videoJitterBufferEmittedCount", 0L);
        newStatistics.put("videoPacketsReceived", 0L);
        newStatistics.put("videoPacketsLost", 0L);
        newStatistics.put("videoWidth", 0L);
        newStatistics.put("videoHeight", 0L);
        newStatistics.put("videoFramesPlayedOut", 0L);
        if (oldStatistics == null) {
            long currentTimestamp = System.currentTimeMillis();
            newStatistics.put("timestamp", currentTimestamp);
            oldStatistics = newStatistics;
        } else {
            PeerConnection PC = pc;
            CompletableFuture<RTCStatsReport> gettingStatsFuture = new CompletableFuture<>();
            if (pc == null) {
                gettingStatsFuture.complete(null);
            } else {
                pc.getStats((report) -> {
                    session.executeOnMainThread(() -> {
                        gettingStatsFuture.complete(report);
                    });
                });
            }
            gettingStatsFuture.thenAccept(report -> {
                if (pc == PC) {
                    long currentTimestamp = System.currentTimeMillis();
                    newStatistics.put("timestamp", currentTimestamp);
                    if (report != null) {
                        RTCStats selectedCandidatePair = null;
                        RTCStats localCandidate = null;
                        RTCStats remoteCandidate = null;
                        RTCStats audioInboundRtp = null;
                        RTCStats videoInboundRtp = null;
                        RTCStats audioTrack = null;
                        RTCStats videoTrack = null;
                        for (RTCStats stats : report.getStatsMap().values()) {
                            switch (stats.getMembers().get("kind") + "-" + stats.getType()) {
                                case "null-transport":
                                    if (stats.getMembers().containsKey("selectedCandidatePairId")) {
                                        selectedCandidatePair = report.getStatsMap().get(stats.getMembers().get("selectedCandidatePairId"));
                                        if (selectedCandidatePair != null) {
                                            localCandidate = report.getStatsMap().get(selectedCandidatePair.getMembers().get("localCandidateId"));
                                            remoteCandidate = report.getStatsMap().get(selectedCandidatePair.getMembers().get("remoteCandidateId"));
                                        }
                                    }
                                    break;
                                case "audio-inbound-rtp":
                                    audioInboundRtp = stats;
                                    break;
                                case "video-inbound-rtp":
                                    videoInboundRtp = stats;
                                    break;
                                case "audio-track":
                                    audioTrack = stats;
                                    break;
                                case "video-track":
                                    videoTrack = stats;
                                    break;
                            }
                        }
                        if (selectedCandidatePair != null && localCandidate != null && remoteCandidate != null) {
                            String transport = localCandidate.getMembers().get("protocol") + " " + localCandidate.getMembers().get("ip") + " " + localCandidate.getMembers().get("port") + " " + remoteCandidate.getMembers().get("ip") + " " + remoteCandidate.getMembers().get("port");
                            if (transports.size() == 0 || !Objects.equals(transports.getFirst(), transport)) {
                                transports.addFirst(transport);
                                if (transports.size() > 5) {
                                    transports.removeLast();
                                }
                            }
                            newStatistics.put("roundTripTime", (long) (((Number) selectedCandidatePair.getMembers().get("currentRoundTripTime")).doubleValue() * 1000));
                        }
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
                    double dT = (newStatistics.get("timestamp") - oldStatistics.get("timestamp")) / 1000.0;
                    MediaStreamAudioStatistics audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, audioTotalDuration, audioTotalRecoveryDuration, audioTotalSilenceDuration, transports);
                    MediaStreamVideoStatistics videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, videoTotalDuration, videoTotalRecoveryDuration, videoTotalFreezesDuration, transports);
                    if (isReceivingAudio()) {
                        audioTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                        if (recoveryStartTimestamp != null) {
                            audioTotalRecoveryDuration += currentTimestamp - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                        }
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
                    if (isReceivingVideo()) {
                        videoTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                        if (recoveryStartTimestamp != null) {
                            videoTotalRecoveryDuration += currentTimestamp - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                        }
                        double videoRate = (newStatistics.get("videoFramesPlayedOut") - oldStatistics.get("videoFramesPlayedOut")) / dT;
                        if (videoRate < 1) {
                            videoTotalFreezesDuration += currentTimestamp - oldStatistics.get("timestamp");
                        }
                        videoStatistics = new MediaStreamVideoStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                         (newStatistics.get("videoBytesReceived") - oldStatistics.get("videoBytesReceived")) * 8.0 / dT,
                                                                         (newStatistics.get("videoJitterBufferDelay") - oldStatistics.get("videoJitterBufferDelay")) * 1.0/ (newStatistics.get("videoJitterBufferEmittedCount") - oldStatistics.get("videoJitterBufferEmittedCount")),
                                                                         (newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")) * 100.0 / (newStatistics.get("videoPacketsReceived") - oldStatistics.get("videoPacketsReceived") + newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")),
                                                                         newStatistics.get("videoWidth").intValue(),
                                                                         newStatistics.get("videoHeight").intValue(),
                                                                         videoRate,
                                                                         videoTotalDuration,
                                                                         videoTotalRecoveryDuration,
                                                                         videoTotalFreezesDuration,
                                                                         transports);
                    }
                    if (audioConsumer != null) {
                        audioConsumer.onAudioStatistics(this, audioStatistics);
                    }
                    if (videoConsumer != null) {
                        videoConsumer.onVideoStatistics(this, videoStatistics);
                    }
                    oldStatistics = newStatistics;
                }
            });
        }
    }

    private String fixLocalSdp(String localSdp) {
        String[] localSdpSections = localSdp.replaceAll("\r\na=candidate:.*", "").replace("\r\nm=", "\r\n\0m=").split("\0");
        for (int i = 0; i < localSdpSections.length; i++) {
            if (localSdpSections[i].startsWith("m=video")) {
                // FIXME: Since WebRTC provides no API for choosing maximum bitrate of the receiving video, we have to
                // munge the offer SDP and add `b=TIAS` attribute for video section manually to set the maximum bitrate
                // of the video which we are going to receive.
                maxVideoBitrate = (videoConsumer != null ? videoConsumer.getMaxVideoBitrate() : Integer.MAX_VALUE);
                if (maxVideoBitrate < Integer.MAX_VALUE) {
                    localSdpSections[i] = localSdpSections[i] + "b=TIAS:" + maxVideoBitrate + "\r\n";
                }
            }
        }
        return TextUtils.join("", localSdpSections);
    }

    private String fixRemoteSdp(String remoteSdp, String localSdp) {
        return remoteSdp;
    }

}
