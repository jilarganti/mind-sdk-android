package com.mind.api.sdk;

import android.os.AsyncTask;
import android.util.Log;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import okhttp3.Call;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.RTCStats;
import org.webrtc.RTCStatsReport;
import org.webrtc.RtpReceiver;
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
class WebRtcPublication implements MediaStreamAudioConsumer, MediaStreamVideoConsumer {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: immutable references to thread-safe objects
    private final String publishURI;
    private final String unpublishURI;

    // Thread-Safety: all methods of `session` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceSession session;

    // Thread-Safety: accessed on the main thread only
    private PeerConnection pc;
    private Future<?> recoveryFuture;
    private int recoveryDelay;
    private Long recoveryStartTimestamp;
    private Call httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private AudioTrack audioTrack;
    private VideoTrack videoTrack;
    private MediaStream stream;
    private boolean destroyed;

    private Future<?> statisticsUpdatingFuture;
    private Map<String, Long> oldStatistics;
    private long audioTotalDuration;
    private long audioTotalRecoveryDuration;
    private long audioTotalSilenceDuration;
    private long videoTotalDuration;
    private long videoTotalRecoveryDuration;
    private long videoTotalFreezesDuration;
    private final LinkedList<String> transports;

    WebRtcPublication(ConferenceSession session, String mediaURI) {
        this.publishURI = mediaURI + "/publish";
        this.unpublishURI = mediaURI + "/unpublish";
        this.session = session;
        this.audioTotalDuration = 0;
        this.audioTotalRecoveryDuration = 0;
        this.audioTotalSilenceDuration = 0;
        this.videoTotalDuration = 0;
        this.videoTotalRecoveryDuration = 0;
        this.videoTotalFreezesDuration = 0;
        this.transports = new LinkedList<>();
    }

    MediaStream getMediaStream() {
        return stream;
    }

    void setMediaStream(MediaStream stream) {
        if (destroyed) {
            throw new IllegalStateException("WebRTC publication to `" + publishURI + "` has been already destroyed");
        }
        if (this.stream != stream) {
            if (this.stream != null) {
                this.stream.removeAudioConsumer(this);
                this.stream.removeVideoConsumer(this);
            }
            if (stream != null) {
                stream.addAudioConsumer(this, 1.0);
                stream.addVideoConsumer(this);
            }
            this.stream = stream;
        }
    }

    boolean hasAudioTrack() {
        return audioTrack != null;
    }

    boolean hasVideoTrack() {
        return videoTrack != null;
    }

    void destroy() {
        destroyed = true;
        release();
        audioTrack = null;
        videoTrack = null;
        if (stream != null) {
            stream.removeAudioConsumer(this);
            stream.removeVideoConsumer(this);
            stream = null;
        }
        audioTotalDuration = 0;
        audioTotalRecoveryDuration = 0;
        audioTotalSilenceDuration = 0;
        videoTotalDuration = 0;
        videoTotalRecoveryDuration = 0;
        videoTotalFreezesDuration = 0;
        transports.clear();
    }

    @Override
    public void onAudioTrack(AudioTrack audioTrack) {
        if (!destroyed) {
            if (this.audioTrack != audioTrack) {
                this.audioTrack = audioTrack;
                if (this.audioTrack != null || this.videoTrack != null) {
                    acquire();
                } else {
                    release();
                }
            }
        }
    }

    @Override
    public void onVideoTrack(VideoTrack videoTrack) {
        if (!destroyed) {
            if (this.videoTrack != videoTrack) {
                this.videoTrack = videoTrack;
                if (this.videoTrack != null || this.audioTrack != null) {
                    acquire();
                } else {
                    release();
                }
            }
        }
    }

    private void acquire() {
        Consumer<Throwable> recover = (exception) -> {
            Log.w(LOGGER_TAG, "WebRTC publication to `" + publishURI + "` will be recovered in " + recoveryDelay + " seconds after a failure", exception);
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
                pc = MindSDK.createPeerConnection(new PeerConnection.Observer() {

                    @Override
                    public void onIceGatheringChange(PeerConnection.IceGatheringState iceGatheringState) {
                        session.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                if (iceGatheringState == PeerConnection.IceGatheringState.COMPLETE && pc.getLocalDescription() != null) {
                                    try {
                                        JSONObject requestDTO = new JSONObject().put("type", "offer").put("sdp", pc.getLocalDescription().description);
                                        session.newHttpPost(publishURI, requestDTO, httpPost -> WebRtcPublication.this.httpPost = httpPost).thenAccept((responseDTO) -> {
                                            AsyncTask.execute(() -> {
                                                if (pc == PC.get()) {
                                                    try {
                                                        SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, responseDTO.getString("sdp"));
                                                        pc.setRemoteDescription(new SdpObserver() {

                                                            @Override
                                                            public void onCreateSuccess(SessionDescription description) {}

                                                            @Override
                                                            public void onSetSuccess() {}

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
                            }
                        });
                    }

                    @Override
                    public void onConnectionChange(PeerConnection.PeerConnectionState connectionState) {
                        session.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                switch (connectionState) {
                                    case CONNECTED:
                                        recoveryDelay = 0;
                                        if (recoveryStartTimestamp != null) {
                                            long dT = System.currentTimeMillis() - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                                            if (audioTrack != null) {
                                                audioTotalRecoveryDuration += dT;
                                            }
                                            if (videoTrack != null) {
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
                                                if (pc.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE) {
                                                    onIceGatheringChange(PeerConnection.IceGatheringState.COMPLETE);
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
                        });
                    }

                    @Override
                    public void onAddTrack(RtpReceiver rtpReceiver, org.webrtc.MediaStream[] mediaStreams) {}

                    @Override
                    public void onSignalingChange(PeerConnection.SignalingState signalingState) {}

                    @Override
                    public void onIceConnectionChange(PeerConnection.IceConnectionState iceConnectionState) {}

                    @Override
                    public void onIceConnectionReceivingChange(boolean receiving) {}

                    @Override
                    public void onIceCandidate(IceCandidate candidate) {}

                    @Override
                    public void onIceCandidatesRemoved(IceCandidate[] iceCandidates) {}

                    @Override
                    public void onAddStream(org.webrtc.MediaStream mediaStream) {}

                    @Override
                    public void onRemoveStream(org.webrtc.MediaStream mediaStream) {}

                    @Override
                    public void onDataChannel(DataChannel dataChannel) {}

                });
                PC.set(pc);
                audioTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                videoTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                if (statisticsUpdatingFuture == null) {
                    oldStatistics = null;
                    updateStatistics();
                    statisticsUpdatingFuture = session.scheduleOnMainThreadWithFixedDelay(this::updateStatistics, 1, TimeUnit.SECONDS);
                }
            }
            audioTransceiver.getSender().setTrack(audioTrack, false);
            audioTransceiver.setDirection(audioTrack != null ? RtpTransceiver.RtpTransceiverDirection.SEND_ONLY : RtpTransceiver.RtpTransceiverDirection.INACTIVE);
            videoTransceiver.getSender().setTrack(videoTrack, false);
            videoTransceiver.setDirection(videoTrack != null ? RtpTransceiver.RtpTransceiverDirection.SEND_ONLY : RtpTransceiver.RtpTransceiverDirection.INACTIVE);
        } catch (Exception exception) {
            recover.accept(exception);
        }
    }

    private void release() {
        abort();
        if (!destroyed) {
            session.newHttpPost(unpublishURI, new JSONObject(), httpPost -> WebRtcPublication.this.httpPost = httpPost);
        }
        if (statisticsUpdatingFuture != null) {
            statisticsUpdatingFuture.cancel(false);
            statisticsUpdatingFuture = null;
        }
        recoveryDelay = 0;
        recoveryStartTimestamp = null;
    }

    private void abort() {
        if (pc != null) {
            PeerConnection pc = this.pc;
            AsyncTask.execute(pc::dispose); // We dispose PeerConnection on the background thread (i.e. out of the main thread) because it the disposing could take significant amount of time (several hundreds ms).
            this.pc = null;
            audioTransceiver = null;
            videoTransceiver = null;
        }
        if (httpPost != null) {
            httpPost.cancel();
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
        newStatistics.put("audioBytesSent", 0L);
        newStatistics.put("audioPacketSendDelay", 0L);
        newStatistics.put("audioPacketsSent", 0L);
        newStatistics.put("audioPacketsLost", 0L);
        newStatistics.put("audioLevel", 0L);
        newStatistics.put("audioSamplesSent", 0L);
        newStatistics.put("videoBytesSent", 0L);
        newStatistics.put("videoPacketSendDelay", 0L);
        newStatistics.put("videoPacketsSent", 0L);
        newStatistics.put("videoPacketsLost", 0L);
        newStatistics.put("videoWidth", 0L);
        newStatistics.put("videoHeight", 0L);
        newStatistics.put("videoFramesSent", 0L);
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
                        RTCStats audioOutboundRtp = null;
                        RTCStats videoOutboundRtp = null;
                        RTCStats audioRemoteInboundRtp = null;
                        RTCStats videoRemoteInboundRtp = null;
                        RTCStats audioTrack = null;
                        RTCStats videoTrack = null;
                        RTCStats audioSource = null;
                        RTCStats videoSource = null;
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
                                case "audio-outbound-rtp":
                                    audioOutboundRtp = stats;
                                    break;
                                case "video-outbound-rtp":
                                    videoOutboundRtp = stats;
                                    break;
                                case "audio-remote-inbound-rtp":
                                    audioRemoteInboundRtp = stats;
                                    break;
                                case "video-remote-inbound-rtp":
                                    videoRemoteInboundRtp = stats;
                                    break;
                                case "audio-track":
                                    audioTrack = stats;
                                    break;
                                case "video-track":
                                    videoTrack = stats;
                                    break;
                                case "audio-media-source":
                                    audioSource = stats;
                                    break;
                                case "video-media-source":
                                    videoSource = stats;
                                    break;
                            }
                        }
                        if (selectedCandidatePair != null && localCandidate != null && remoteCandidate != null) {
                            String transport = localCandidate.getMembers().get("protocol") + " " + localCandidate.getMembers().get("ip") + " " + localCandidate.getMembers().get("port") + " " + remoteCandidate.getMembers().get("ip") + " " + remoteCandidate.getMembers().get("port");
                            if (transports.isEmpty() || !Objects.equals(transports.getFirst(), transport)) {
                                transports.addFirst(transport);
                                if (transports.size() > 5) {
                                    transports.removeLast();
                                }
                            }
                            newStatistics.put("roundTripTime", (long) (((Number) selectedCandidatePair.getMembers().get("currentRoundTripTime")).doubleValue() * 1000));
                        }
                        if (audioOutboundRtp != null) {
                            newStatistics.put("audioBytesSent", ((Number) audioOutboundRtp.getMembers().get("bytesSent")).longValue());
                            newStatistics.put("audioPacketSendDelay", 0L); // TODO: Replace with `totalPacketSendDelay` when it is added
                            newStatistics.put("audioPacketsSent", ((Number) audioOutboundRtp.getMembers().get("packetsSent")).longValue());
                        }
                        if (audioRemoteInboundRtp != null) {
                            newStatistics.put("audioPacketsLost", (long) ((Number) audioRemoteInboundRtp.getMembers().get("packetsLost")).intValue());
                        }
                        if (audioSource != null) {
                            newStatistics.put("audioLevel", (long) (((Number) audioSource.getMembers().get("audioLevel")).doubleValue() * 100));
                            newStatistics.put("audioSamplesSent", (long) (((Number) audioSource.getMembers().get("totalSamplesDuration")).doubleValue() * 48000));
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
                    }
                    double dT = (newStatistics.get("timestamp") - oldStatistics.get("timestamp")) / 1000.0;
                    MediaStreamAudioStatistics audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, audioTotalDuration, audioTotalRecoveryDuration, audioTotalSilenceDuration, transports);
                    MediaStreamVideoStatistics videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, videoTotalDuration, videoTotalRecoveryDuration, videoTotalFreezesDuration, transports);
                    if (this.audioTrack != null) {
                        audioTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                        if (recoveryStartTimestamp != null) {
                            audioTotalRecoveryDuration += currentTimestamp - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                        }
                        audioStatistics = new MediaStreamAudioStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                         (newStatistics.get("audioBytesSent") - oldStatistics.get("audioBytesSent")) * 8.0 / dT,
                                                                         (newStatistics.get("audioPacketSendDelay") - oldStatistics.get("audioPacketSendDelay")) * 1.0 / (newStatistics.get("audioPacketsSent") - oldStatistics.get("audioPacketsSent")),
                                                                         (newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")) * 100.0 / (newStatistics.get("audioPacketsSent") - oldStatistics.get("audioPacketsSent") + newStatistics.get("audioPacketsLost") - oldStatistics.get("audioPacketsLost")),
                                                                         newStatistics.get("audioLevel").intValue(),
                                                                         (newStatistics.get("audioSamplesSent") - oldStatistics.get("audioSamplesSent")) / dT,
                                                                         audioTotalDuration,
                                                                         audioTotalRecoveryDuration,
                                                                         audioTotalSilenceDuration,
                                                                         transports);
                    }
                    if (this.videoTrack != null) {
                        videoTotalDuration += currentTimestamp - oldStatistics.get("timestamp");
                        if (recoveryStartTimestamp != null) {
                            videoTotalRecoveryDuration += currentTimestamp - Math.max(recoveryStartTimestamp, oldStatistics.get("timestamp"));
                        }
                        videoStatistics = new MediaStreamVideoStatistics(newStatistics.get("roundTripTime").intValue(),
                                                                         (newStatistics.get("videoBytesSent") - oldStatistics.get("videoBytesSent")) * 8.0 / dT,
                                                                         (newStatistics.get("videoPacketSendDelay") - oldStatistics.get("videoPacketSendDelay")) * 1.0 / (newStatistics.get("videoPacketsSent") - oldStatistics.get("videoPacketsSent")),
                                                                         (newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")) * 100.0 / (newStatistics.get("videoPacketsSent") - oldStatistics.get("videoPacketsSent") + newStatistics.get("videoPacketsLost") - oldStatistics.get("videoPacketsLost")),
                                                                         newStatistics.get("videoWidth").intValue(),
                                                                         newStatistics.get("videoHeight").intValue(),
                                                                         (newStatistics.get("videoFramesSent") - oldStatistics.get("videoFramesSent")) / dT,
                                                                         videoTotalDuration,
                                                                         videoTotalRecoveryDuration,
                                                                         videoTotalFreezesDuration,
                                                                         transports);
                    }
                    stream.onAudioStatistics(this, audioStatistics);
                    stream.onVideoStatistics(this, videoStatistics);
                    oldStatistics = newStatistics;
                }
            });
        }
    }

}
