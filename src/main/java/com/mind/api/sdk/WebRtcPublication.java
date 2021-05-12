package com.mind.api.sdk;

import android.os.AsyncTask;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.MainThread;
import com.mind.api.sdk.MindSDK.PeerConnection;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import okhttp3.Call;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection.IceGatheringState;
import org.webrtc.PeerConnection.PeerConnectionState;
import org.webrtc.RTCStats;
import org.webrtc.RTCStatsReport;
import org.webrtc.RtpParameters;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@MainThread
class WebRtcPublication implements MediaStreamAudioConsumer, MediaStreamVideoConsumer {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: all methods of `session` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceSession session;

    private final String publishURI;
    private final String unpublishURI;
    private PeerConnection pc; // Thread-Safety: accessed on the background treadh and on the main thread
    private boolean negotiating;
    private Future<?> recoveryFuture;
    private int recoveryDelay;
    private Long recoveryStartTimestamp;
    private Call httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private MediaStreamAudioBuffer audioBuffer;
    private MediaStreamVideoBuffer videoBuffer;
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
        this.session = session;
        this.publishURI = mediaURI + "/publish";
        this.unpublishURI = mediaURI + "/unpublish";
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
            this.stream = stream;
            if (stream != null) {
                stream.addAudioConsumer(this, 1.0);
                stream.addVideoConsumer(this);
            }
        }
    }

    boolean isSendingAudio() {
        return audioBuffer != null;
    }

    boolean isSendingVideo() {
        return videoBuffer != null;
    }

    void destroy() {
        destroyed = true;
        release();
        audioBuffer = null;
        videoBuffer = null;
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
    public void onAudioBuffer(MediaStreamAudioBuffer audioBuffer, MediaStream supplier) {
        if (!destroyed) {
            if (this.audioBuffer != audioBuffer) {
                this.audioBuffer = audioBuffer;
                if (isSendingAudio() || isSendingVideo()) {
                    acquire();
                } else {
                    release();
                }
            }
        }
    }

    @Override
    public void onVideoBuffer(MediaStreamVideoBuffer videoBuffer, MediaStream supplier) {
        if (!destroyed) {
            if (this.videoBuffer != videoBuffer) {
                this.videoBuffer = videoBuffer;
                if (isSendingVideo() || isSendingAudio()) {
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
                                            if (isSendingAudio()) {
                                                audioTotalRecoveryDuration += dT;
                                            }
                                            if (isSendingVideo()) {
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
                                                        session.newHttpPost(publishURI, requestDTO, httpPost -> WebRtcPublication.this.httpPost = httpPost).thenAccept((responseDTO) -> {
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
                audioTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, createAudioTransceiverInit());
                videoTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, createVideoTransceiverInit());
                if (statisticsUpdatingFuture == null) {
                    oldStatistics = null;
                    updateStatistics();
                    statisticsUpdatingFuture = session.scheduleOnMainThreadWithFixedDelay(this::updateStatistics, 1, TimeUnit.SECONDS);
                }
            }
            if (isSendingAudio()) {
                audioTransceiver.getSender().setTrack(audioBuffer.getTrack(), false);
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                configureAudioTransceiver();
            } else {
                audioTransceiver.getSender().setTrack(null, false);
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
            }
            if (isSendingVideo()) {
                videoTransceiver.getSender().setTrack(videoBuffer.getTrack(), false);
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                configureVideoTransceiver();
            } else {
                videoTransceiver.getSender().setTrack(null, false);
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
            }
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
        negotiating = false;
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
                            if (transports.size() == 0 || !Objects.equals(transports.getFirst(), transport)) {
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
                    }
                    double dT = (newStatistics.get("timestamp") - oldStatistics.get("timestamp")) / 1000.0;
                    MediaStreamAudioStatistics audioStatistics = new MediaStreamAudioStatistics(0, 0, 0, 0, 0, 0, audioTotalDuration, audioTotalRecoveryDuration, audioTotalSilenceDuration, transports);
                    MediaStreamVideoStatistics videoStatistics = new MediaStreamVideoStatistics(0, 0, 0, 0, 0, 0, 0, videoTotalDuration, videoTotalRecoveryDuration, videoTotalFreezesDuration, transports);
                    if (isSendingAudio()) {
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
                    if (isSendingVideo()) {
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

    private RtpTransceiver.RtpTransceiverInit createAudioTransceiverInit() {
        RtpTransceiver.RtpTransceiverDirection direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE;
        List<RtpParameters.Encoding> encodings = Collections.emptyList();
        return new RtpTransceiver.RtpTransceiverInit(direction, Collections.emptyList(), encodings);
    }

    private RtpTransceiver.RtpTransceiverInit createVideoTransceiverInit() {
        RtpTransceiver.RtpTransceiverDirection direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE;
        RtpParameters.Encoding highRtpEncodingParameters = new RtpParameters.Encoding("h", false, 1.0);
        RtpParameters.Encoding mediumRtpEncodingParameters = new RtpParameters.Encoding("m", false, 2.0);
        RtpParameters.Encoding lowRtpEncodingParameters = new RtpParameters.Encoding("l", false, 4.0);
        List<RtpParameters.Encoding> encodings = Arrays.asList(lowRtpEncodingParameters, mediumRtpEncodingParameters, highRtpEncodingParameters);
        return new RtpTransceiver.RtpTransceiverInit(direction, Collections.emptyList(), encodings);
    }

    private void configureAudioTransceiver() {}

    private void configureVideoTransceiver() {
        RtpParameters parameters = videoTransceiver.getSender().getParameters();
        int p = 0;
        for (int i = 0; i < videoBuffer.getAdaptivity(); i++) {
            p += Math.pow(4, i);
        }
        for (int i = 0; i < parameters.encodings.size(); i++) {
            parameters.encodings.get(i).active = false;
            parameters.encodings.get(i).scaleResolutionDownBy = videoBuffer.getScale() * Math.pow(2, parameters.encodings.size() - 1 - i);
            parameters.encodings.get(i).maxBitrateBps = 0;
        }
        int totalMaxBitrate = 0;
        for (int i = videoBuffer.getAdaptivity() - 1; i >= 0; i--) {
            int maxBitrate = (int) (videoBuffer.getBitrate() / p * Math.pow(4, videoBuffer.getAdaptivity() - 1 - i));
            totalMaxBitrate += maxBitrate;
            if (i == videoBuffer.getAdaptivity() - 1 || totalMaxBitrate <= stream.getMaxVideoBitrate()) {
                int j = parameters.encodings.size() - 1 - i;
                parameters.encodings.get(j).active = true;
                parameters.encodings.get(j).maxBitrateBps = maxBitrate;
            }
        }
        // FIXME: In case of CPU overloading we prefer VP8 encoder to maintain resolution because otherwise if `scale`
        // didn't equal `1.0` the encoder would fail during the reinitialization due to
        // <https://webrtc.googlesource.com/src/+/master/modules/video_coding/utility/simulcast_utility.cc#42>.
        parameters.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION;
        videoTransceiver.getSender().setParameters(parameters);
    }

    private String fixLocalSdp(String localSdp) {
        String[] localSdpSections = localSdp.replaceAll("\r\na=candidate:.*", "").replace("\r\nm=", "\r\n\0m=").split("\0");
        for (int i = 0; i < localSdpSections.length; i++) {
            if (localSdpSections[i].startsWith("m=video")) {
                // FIXME: Mind API doesn't support switching simulcast on/off on the fly, but WebRTC library doesn't
                // add simulcast attributes to video sections which are initialized in `inactive` state, that's why we
                // have to add all necessary simulcast attributes to the offer SDP, if they are missing.
                if (!localSdpSections[i].contains("\r\na=simulcast")) {
                    localSdpSections[i] = localSdpSections[i] + "a=rid:h send\r\na=rid:m send\r\na=rid:l send\r\na=simulcast:send h;~m;~l\r\n";
                }
                // FIXME: According to <https://tools.ietf.org/html/draft-ietf-mmusic-sdp-simulcast-14#section-5.2>
                // RIDs in `a=simulcast` attribute should be listed in order of preference (from the most preferred to
                // the least preferred), but WebRTC library supports only reverse order and any attempt to use the
                // order described in the RFC, would end up with a failure of VP8 encoder during initialization due to
                // <https://webrtc.googlesource.com/src/+/master/modules/video_coding/utility/simulcast_utility.cc#42>.
                // That's why we have to reverse RIDs in local SDP before sending it to Mind API.
                localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=simulcast:send (~?l);(~?m);(~?h)", "\r\na=simulcast:send $3;$2;$1");
            }
        }
        return TextUtils.join("", localSdpSections);
    }

    private String fixRemoteSdp(String remoteSdp, String localSdp) {
        String[] remoteSdpSections = remoteSdp.replace("\r\nm=", "\r\n\0m=").split("\0");
        String[] localSdpSections = localSdp.replace("\r\nm=", "\r\n\0m=").split("\0");
        for (int i = 0; i < remoteSdpSections.length; i++) {
            if (remoteSdpSections[i].startsWith("m=video")) {
                // FIXME: Mind API doesn't support switching simulcast on/off on the fly, but WebRTC library doesn't
                // add simulcast attributes to video sections which are initialized in `inactive` state, that's why we
                // have to remove all simulcast attributes from the answer SDP, if thew were added to the offer SDP.
                if (!localSdpSections[i].contains("\r\na=simulcast")) {
                    remoteSdpSections[i] = remoteSdpSections[i].replaceAll("\r\na=(rid:[hml]|simulcast).*", "");
                }
                // FIXME: According to <https://tools.ietf.org/html/draft-ietf-mmusic-sdp-simulcast-14#section-5.2>
                // RIDs in `a=simulcast` attribute should be listed in order of preference (from the most preferred to
                // the least preferred), but WebRTC library supports only reverse order and any attempt to use the
                // order described in the RFC, would end up with a failure of VP8 encoder during initialization due to
                // <https://webrtc.googlesource.com/src/+/master/modules/video_coding/utility/simulcast_utility.cc#42>.
                // That's why we have to reverse RIDs in remote SDP after receiving it from Mind API.
                remoteSdpSections[i] = remoteSdpSections[i].replaceFirst("\r\na=simulcast:recv (~?h);(~?m);(~?l)", "\r\na=simulcast:recv $3;$2;$1");
            }
        }
        return TextUtils.join("", remoteSdpSections);
    }

}