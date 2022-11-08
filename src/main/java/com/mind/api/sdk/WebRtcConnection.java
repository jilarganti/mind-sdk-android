package com.mind.api.sdk;

import android.os.AsyncTask;
import android.text.TextUtils;
import androidx.annotation.MainThread;
import com.mind.api.sdk.MindSDK.PeerConnection;
import java9.util.concurrent.CompletableFuture;
import java9.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection.PeerConnectionState;
import org.webrtc.RTCStats;
import org.webrtc.RTCStatsReport;
import org.webrtc.RtpParameters;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.VideoTrack;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import java.util.stream.Collectors;

@MainThread
class WebRtcConnection implements MediaStreamAudioConsumer, MediaStreamVideoConsumer, MediaStreamAudioSupplier, MediaStreamVideoSupplier {

    // Thread-Safety: all methods of `session` except `executeOnMainThread` are accessed on the main thread only
    private final Session session;

    private PeerConnection pc; // Thread-Safety: accessed on the background thread and on the main thread
    private String localSdp;
    private String remoteSdp;
    private Future<?> negotiationFuture;
    private int negotiations;
    private Future<?> httpPost;
    private DataChannel dataChannel;
    private boolean dataChannelOpened;
    private final WebRtcPublication primaryPublication;
    private final WebRtcPublication secondaryPublication;
    private boolean destroyed;

    private Future<?> statisticsUpdatingFuture;
    private Map<String, Long> oldStatistics;
    private final LinkedList<String> transports;

    private List<WebRtcSubscription> subscriptions = new ArrayList<>();

    private DistortionRegistry distortionRegistry;

    WebRtcConnection(Session session) {
        this.session = session;
        this.primaryPublication = new WebRtcPublication();
        this.secondaryPublication = new WebRtcPublication();
        this.transports = new LinkedList<>();
        this.distortionRegistry = new DistortionRegistry();
    }

    void onOpened() {}

    void onMessageReceived(String message) {}

    void onFailed(Throwable exception) {}

    void onClosed(int code) {}

    void open() {
        Consumer<Throwable> onFailed = (exception) -> {
            abort();
            onFailed(exception);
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
                                    case FAILED:
                                        onFailed.accept(new RuntimeException("Connection failed"));
                                        break;
                                }
                            }
                        });
                    }

                    @Override
                    public void onRenegotiationNeeded() {
                        session.executeOnMainThread(() -> {
                            if (negotiationFuture == null) {
                                negotiationFuture = session.scheduleOnMainThread(() -> {
                                    if (pc == PC.get()) {
                                        negotiationFuture = null;
                                        negotiations++;
                                        if (negotiations == 1) {
                                            pc.createOffer(new SdpObserver() {

                                                @Override
                                                public void onCreateSuccess(SessionDescription description) {
                                                    session.executeOnMainThread(() -> {
                                                        if (pc == PC.get()) {
                                                            String localSdp = enableRedForOpus(description.description);
                                                            WebRtcConnection.this.localSdp = fixLocalSdp(localSdp);
                                                            AsyncTask.execute(() -> {
                                                                if (pc == PC.get()) {
                                                                    pc.setLocalDescription(this, new SessionDescription(SessionDescription.Type.OFFER, localSdp));
                                                                }
                                                            });
                                                        }
                                                    });
                                                }

                                                @Override
                                                public void onSetSuccess() {
                                                    session.executeOnMainThread(() -> {
                                                        if (pc == PC.get()) {
                                                            try {
                                                                JSONObject requestDTO = new JSONObject().put("sdp", localSdp);
                                                                session.newHttpPost("/", requestDTO, httpPost -> WebRtcConnection.this.httpPost = httpPost).thenAccept((responseDTO) -> {
                                                                    if (pc == PC.get()) {
                                                                        try {
                                                                            WebRtcConnection.this.remoteSdp = responseDTO.getString("sdp");
                                                                            String remoteSdp = fixRemoteSdp(WebRtcConnection.this.remoteSdp, pc.getLocalDescription().description);
                                                                            SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, remoteSdp);
                                                                            AsyncTask.execute(() -> {
                                                                                if (pc == PC.get()) {
                                                                                    pc.setRemoteDescription(new SdpObserver() {

                                                                                        @Override
                                                                                        public void onCreateSuccess(SessionDescription description) {}

                                                                                        @Override
                                                                                        public void onSetSuccess() {
                                                                                            session.executeOnMainThread(() -> {
                                                                                                if (pc == PC.get()) {
                                                                                                    negotiations--;
                                                                                                    if (negotiations > 0) {
                                                                                                        negotiations = 0;
                                                                                                        pc.onRenegotiationNeeded();
                                                                                                    }
                                                                                                }
                                                                                            });
                                                                                        }

                                                                                        @Override
                                                                                        public void onCreateFailure(String error) {
                                                                                            session.executeOnMainThread(() -> {
                                                                                                if (pc == PC.get()) {
                                                                                                    onFailed.accept(new RuntimeException("Can't create remote session description: " + error));
                                                                                                }
                                                                                            });
                                                                                        }

                                                                                        @Override
                                                                                        public void onSetFailure(String error) {
                                                                                            session.executeOnMainThread(() -> {
                                                                                                if (pc == PC.get()) {
                                                                                                    onFailed.accept(new RuntimeException("Can't set remote session description: " + error));
                                                                                                }
                                                                                            });
                                                                                        }

                                                                                    }, description);
                                                                                }
                                                                            });
                                                                        } catch (Exception exception) {
                                                                            session.executeOnMainThread(() -> {
                                                                                onFailed.accept(exception);
                                                                            });
                                                                        }
                                                                    }
                                                                }).exceptionally((exception) -> {
                                                                    if (pc == PC.get()) {
                                                                        onFailed.accept(exception);
                                                                    }
                                                                    return null;
                                                                });
                                                            } catch (JSONException exception) {
                                                                onFailed.accept(exception);
                                                            }
                                                        }
                                                    });
                                                }

                                                @Override
                                                public void onCreateFailure(String error) {
                                                    session.executeOnMainThread(() -> {
                                                        if (pc == PC.get()) {
                                                            onFailed.accept(new RuntimeException("Can't create local session description: " + error));
                                                        }
                                                    });
                                                }

                                                @Override
                                                public void onSetFailure(String error) {
                                                    session.executeOnMainThread(() -> {
                                                        if (pc == PC.get()) {
                                                            onFailed.accept(new RuntimeException("Can't set local session description: " + error));
                                                        }
                                                    });
                                                }

                                            }, new MediaConstraints());
                                        }
                                    }
                                }, 0, TimeUnit.MILLISECONDS);
                            }
                        });
                    }

                };
                PC.set(pc);
                dataChannel = pc.createDataChannel("", createDataChannelInit(), new DataChannel.Observer() {

                    @Override
                    public void onStateChange() {
                        session.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                switch (dataChannel.state()) {
                                    case OPEN:
                                        dataChannelOpened = true;
                                        open();
                                        onOpened();
                                        break;
                                    case CLOSED:
                                        if (pc != null) {
                                            onFailed.accept(new Error("Data channel closed without closing code"));
                                        }
                                        break;
                                }
                            }
                        });
                    }

                    @Override
                    public void onMessage(DataChannel.Buffer buffer) {
                        if (!buffer.binary) {
                            String message = StandardCharsets.UTF_8.decode(buffer.data).toString();
                            session.executeOnMainThread(() -> {
                                if (pc == PC.get()) {
                                    if (Objects.equals(message, "4000") || Objects.equals(message, "4001")) {
                                        onClosed(Integer.parseInt(message));
                                    } else {
                                        onMessageReceived(message);
                                    }
                                }
                            });
                        }
                    }

                    @Override
                    public void onBufferedAmountChange(long previousAmount) {}

                });
                if (statisticsUpdatingFuture == null) {
                    if (primaryPublication.getStream() != null) {
                        primaryPublication.getStream().resetStatistics();
                    }
                    if (secondaryPublication.getStream() != null) {
                        secondaryPublication.getStream().resetStatistics();
                    }
                    for (WebRtcSubscription subscription : subscriptions) {
                        if (subscription.getAudioConsumer() != null || subscription.getVideoConsumer() != null) {
                            MediaStream stream = subscription.getAudioConsumer() != null ? subscription.getAudioConsumer() : subscription.getVideoConsumer();
                            stream.resetStatistics();
                        }
                    }
                    oldStatistics = null;
                    updateStatistics();
                    statisticsUpdatingFuture = session.scheduleOnMainThreadWithFixedDelay(this::updateStatistics, 1, TimeUnit.SECONDS);
                }
            }
            if (dataChannelOpened) {
                if (primaryPublication.getAudioTransceiver() == null) {
                    primaryPublication.setAudioTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, createAudioTransceiverInit()));
                }
                if (primaryPublication.getVideoTransceiver() == null) {
                    primaryPublication.setVideoTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, createVideoTransceiverInit()));
                }
                if (secondaryPublication.getAudioTransceiver() == null) {
                    secondaryPublication.setAudioTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, createAudioTransceiverInit()));
                }
                if (secondaryPublication.getVideoTransceiver() == null) {
                    secondaryPublication.setVideoTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, createVideoTransceiverInit()));
                }
                if (isSendingPrimaryAudio()) {
                    primaryPublication.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                    primaryPublication.getAudioTransceiver().getSender().setTrack(primaryPublication.getAudioBuffer().getTrack(), false);
                    configureAudioTransceiver(primaryPublication.getAudioTransceiver(), primaryPublication.getAudioBuffer(), primaryPublication.getStream());
                } else {
                    primaryPublication.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    primaryPublication.getAudioTransceiver().getSender().setTrack(null, false);
                }
                if (isSendingPrimaryVideo()) {
                    primaryPublication.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                    primaryPublication.getVideoTransceiver().getSender().setTrack(primaryPublication.getVideoBuffer().getTrack(), false);
                    configureVideoTransceiver(primaryPublication.getVideoTransceiver(), primaryPublication.getVideoBuffer(), primaryPublication.getStream());
                } else {
                    primaryPublication.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    primaryPublication.getVideoTransceiver().getSender().setTrack(null, false);
                }
                if (isSendingSecondaryAudio()) {
                    secondaryPublication.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                    secondaryPublication.getAudioTransceiver().getSender().setTrack(secondaryPublication.getAudioBuffer().getTrack(), false);
                    configureAudioTransceiver(secondaryPublication.getAudioTransceiver(), secondaryPublication.getAudioBuffer(), secondaryPublication.getStream());
                } else {
                    secondaryPublication.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    secondaryPublication.getAudioTransceiver().getSender().setTrack(null, false);
                }
                if (isSendingSecondaryVideo()) {
                    secondaryPublication.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY);
                    secondaryPublication.getVideoTransceiver().getSender().setTrack(secondaryPublication.getVideoBuffer().getTrack(), false);
                    configureVideoTransceiver(secondaryPublication.getVideoTransceiver(), secondaryPublication.getVideoBuffer(), secondaryPublication.getStream());
                } else {
                    secondaryPublication.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    secondaryPublication.getVideoTransceiver().getSender().setTrack(null, false);
                }
                for (WebRtcSubscription subscription : subscriptions) {
                    if (subscription.getAudioTransceiver() == null) {
                        subscription.setAudioTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE)));
                    }
                    if (subscription.getVideoTransceiver() == null) {
                        subscription.setVideoTransceiver(pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE)));
                    }
                    if (subscription.getAudioConsumer() != null) {
                        if (subscription.getAudioTransceiver().getDirection() != RtpTransceiver.RtpTransceiverDirection.RECV_ONLY) {
                            subscription.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                            subscription.getAudioConsumer().onAudioBuffer(new MediaStreamAudioBuffer((AudioTrack) subscription.getAudioTransceiver().getReceiver().track(), true));
                        }
                    } else {
                        subscription.getAudioTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    }
                    if (subscription.getVideoConsumer() != null) {
                        if (subscription.getVideoTransceiver().getDirection() != RtpTransceiver.RtpTransceiverDirection.RECV_ONLY) {
                            subscription.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                            subscription.getVideoConsumer().onVideoBuffer(new MediaStreamVideoBuffer((VideoTrack) subscription.getVideoTransceiver().getReceiver().track(), true, Integer.MAX_VALUE, 1, 1.0));
                        }
                    } else {
                        subscription.getVideoTransceiver().setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    }
                }
            }
            pc.onRenegotiationNeeded();
        } catch (Exception exception) {
            onFailed.accept(exception);
        }
    }

    void close() {
        destroyed = true;
        abort();
        if (statisticsUpdatingFuture != null) {
            statisticsUpdatingFuture.cancel(false);
            statisticsUpdatingFuture = null;
        }
        primaryPublication.setAudioBuffer(null);
        primaryPublication.setVideoBuffer(null);
        if (primaryPublication.getStream() != null) {
            primaryPublication.getStream().removeAudioConsumer(this);
            primaryPublication.getStream().removeVideoConsumer(this);
            primaryPublication.setStream(null);
        }
        secondaryPublication.setAudioBuffer(null);
        secondaryPublication.setVideoBuffer(null);
        if (secondaryPublication.getStream() != null) {
            secondaryPublication.getStream().removeAudioConsumer(this);
            secondaryPublication.getStream().removeVideoConsumer(this);
            secondaryPublication.setStream(null);
        }
        transports.clear();
    }

    MediaStream getPrimaryMediaStream() {
        return primaryPublication.getStream();
    }

    void setPrimaryMediaStream(MediaStream primaryStream) {
        if (destroyed) {
            throw new IllegalStateException("WebRTC connection has been already destroyed");
        }
        if (primaryPublication.getStream() != primaryStream) {
            if (primaryPublication.getStream()!= null) {
                primaryPublication.getStream().removeAudioConsumer(this);
                primaryPublication.getStream().removeVideoConsumer(this);
            }
            primaryPublication.setStream(primaryStream);
            if (primaryStream != null) {
                primaryStream.addAudioConsumer(this, 1.0);
                primaryStream.addVideoConsumer(this);
            }
        }
    }

    boolean isSendingPrimaryAudio() {
        return primaryPublication.getAudioBuffer() != null;
    }

    boolean isSendingPrimaryVideo() {
        return primaryPublication.getVideoBuffer() != null;
    }

    MediaStream getSecondaryMediaStream() {
        return secondaryPublication.getStream();
    }

    void setSecondaryMediaStream(MediaStream secondaryStream) {
        if (destroyed) {
            throw new IllegalStateException("WebRTC connection has been already destroyed");
        }
        if (secondaryPublication.getStream() != secondaryStream) {
            if (secondaryPublication.getStream() != null) {
                secondaryPublication.getStream().removeAudioConsumer(this);
                secondaryPublication.getStream().removeVideoConsumer(this);
            }
            secondaryPublication.setStream(secondaryStream);
            if (secondaryStream != null) {
                secondaryStream.addAudioConsumer(this, 1.0);
                secondaryStream.addVideoConsumer(this);
            }
        }
    }

    boolean isSendingSecondaryAudio() {
        return secondaryPublication.getAudioBuffer() != null;
    }

    boolean isSendingSecondaryVideo() {
        return secondaryPublication.getVideoBuffer() != null;
    }

    @Override
    public void onAudioBuffer(MediaStreamAudioBuffer audioBuffer, MediaStream supplier) {
        if (!destroyed) {
            if (supplier == primaryPublication.getStream()) {
                if (primaryPublication.getAudioBuffer() != audioBuffer) {
                    primaryPublication.setAudioBuffer(audioBuffer);
                    open();
                }
            }
            if (supplier == secondaryPublication.getStream()) {
                if (secondaryPublication.getAudioBuffer() != audioBuffer) {
                    secondaryPublication.setAudioBuffer(audioBuffer);
                    open();
                }
            }
        }
    }

    @Override
    public void onVideoBuffer(MediaStreamVideoBuffer videoBuffer, MediaStream supplier) {
        if (!destroyed) {
            if (supplier == primaryPublication.getStream()) {
                if (primaryPublication.getVideoBuffer() != videoBuffer) {
                    primaryPublication.setVideoBuffer(videoBuffer);
                    open();
                }
            }
            if (supplier == secondaryPublication.getStream()) {
                if (secondaryPublication.getVideoBuffer() != videoBuffer) {
                    secondaryPublication.setVideoBuffer(videoBuffer);
                    open();
                }
            }
        }
    }

    @Override
    public void addAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            WebRtcSubscription subscription = getSubscription(consumer);
            subscription.setAudioConsumer(consumer);
            distortionRegistry.addMtid(consumer.getLabel() + "#audio");
            open();
        }
    }

    @Override
    public void removeAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            WebRtcSubscription subscription = getSubscription(consumer);
            subscription.setAudioConsumer(null);
            distortionRegistry.removeMtid(consumer.getLabel() + "#audio");
            consumer.onAudioBuffer(null);
            open();
        }
    }

    @Override
    public void addVideoConsumer(MediaStream consumer) {
        if (!destroyed) {
            WebRtcSubscription subscription = getSubscription(consumer);
            subscription.setVideoConsumer(consumer);
            distortionRegistry.addMtid(consumer.getLabel() + "#video");
            open();
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (!destroyed) {
            WebRtcSubscription subscription = getSubscription(consumer);
            subscription.setVideoConsumer(null);
            distortionRegistry.removeMtid(consumer.getLabel() + "#video");
            consumer.onVideoBuffer(null);
            open();
        }
    }

    private WebRtcSubscription getSubscription(MediaStream stream) {
        for (WebRtcSubscription subscription : subscriptions) {
            if (subscription.getAudioConsumer() == stream || subscription.getVideoConsumer() == stream) {
                return subscription;
            }
        }
        for (WebRtcSubscription subscription : subscriptions) {
            if (subscription.getAudioConsumer() == null && subscription.getVideoConsumer() == null) {
                return subscription;
            }
        }
        WebRtcSubscription subscription = new WebRtcSubscription();
        subscriptions.add(subscription);
        return subscription;
    }

    private void abort() {
        if (negotiationFuture != null) {
            negotiationFuture.cancel(false);
            negotiationFuture = null;
        }
        negotiations = 0;
        if (dataChannel != null) {
            if (destroyed) {
                dataChannel.close();
            }
            dataChannel = null;
            dataChannelOpened = false;
        }
        if (pc != null) {
            PeerConnection pc = this.pc;
            AsyncTask.execute(pc::dispose); // We dispose PeerConnection on the background thread (i.e. out of the main thread) because it the disposing could take significant amount of time (several hundreds ms).
            this.pc = null;
            localSdp = null;
            remoteSdp = null;
            primaryPublication.setAudioTransceiver(null);
            primaryPublication.setVideoTransceiver(null);
            secondaryPublication.setAudioTransceiver(null);
            secondaryPublication.setVideoTransceiver(null);
            for (WebRtcSubscription subscription : subscriptions) {
                if (subscription.getAudioConsumer() != null) {
                    subscription.getAudioConsumer().onAudioBuffer(null);
                }
                if (subscription.getVideoConsumer() != null) {
                    subscription.getVideoConsumer().onVideoBuffer(null);
                }
                subscription.setAudioTransceiver(null);
                subscription.setVideoTransceiver(null);
            }
            subscriptions = subscriptions.stream().filter(subscription -> subscription.getAudioConsumer() != null || subscription.getVideoConsumer() != null).collect(Collectors.toList());
        }
        if (httpPost != null) {
            httpPost.cancel(true);
            httpPost = null;
        }
        if (oldStatistics != null) {
            if (primaryPublication.getStream() != null) {
                primaryPublication.getStream().resetStatistics();
            }
            if (secondaryPublication.getStream() != null) {
                secondaryPublication.getStream().resetStatistics();
            }
            for (WebRtcSubscription subscription : subscriptions) {
                if (subscription.getAudioConsumer() != null || subscription.getVideoConsumer() != null) {
                    MediaStream stream = subscription.getAudioConsumer() != null ? subscription.getAudioConsumer() : subscription.getVideoConsumer();
                    stream.resetStatistics();
                }
            }
            oldStatistics = null;
            updateStatistics();
        }
    }

    private void updateStatistics() {
        Map<String, Long> newStatistics = new HashMap<>();
        if (oldStatistics == null) {
            session.updateStatistics(null);
            if (primaryPublication.getStream() != null) {
                primaryPublication.getStream().updateStatistics(null, transports);
            }
            if (secondaryPublication.getStream() != null) {
                secondaryPublication.getStream().updateStatistics(null, transports);
            }
            for (WebRtcSubscription subscription : subscriptions) {
                if (subscription.getAudioConsumer() != null || subscription.getVideoConsumer() != null) {
                    MediaStream stream = subscription.getAudioConsumer() != null ? subscription.getAudioConsumer() : subscription.getVideoConsumer();
                    stream.updateStatistics(null, transports);
                }
            }
            oldStatistics = newStatistics;
        } else {
            PeerConnection PC = pc;
            CompletableFuture<RTCStatsReport> gettingStatsFuture = new CompletableFuture<>();
            if (!dataChannelOpened) {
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
                    // TODO: This `if` should be removed in the Mind Android SDK 5.0.0.
                    if (report != null) {
                        RTCStats selectedCandidatePair = null;
                        RTCStats localCandidate = null;
                        RTCStats remoteCandidate = null;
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
                        }
                    }
                    session.updateStatistics(report);
                    if (primaryPublication.getStream() != null) {
                        primaryPublication.getStream().updateStatistics(report, transports);
                    }
                    if (secondaryPublication.getStream() != null) {
                        secondaryPublication.getStream().updateStatistics(report, transports);
                    }
                    for (WebRtcSubscription subscription : subscriptions) {
                        if (subscription.getAudioConsumer() != null || subscription.getVideoConsumer() != null) {
                            MediaStream stream = subscription.getAudioConsumer() != null ? subscription.getAudioConsumer() : subscription.getVideoConsumer();
                            stream.updateStatistics(report, transports);
                            if (report != null) {
                                if (subscription.getAudioConsumer() != null && stream.getAudioStatistics().getRate() < 40_000) {
                                    distortionRegistry.registerDistortion(subscription.getAudioConsumer().getLabel() + "#audio");
                                }
                                if (subscription.getVideoConsumer() != null && stream.getVideoStatistics().getRate() < 1) {
                                    distortionRegistry.registerDistortion(subscription.getVideoConsumer().getLabel() + "#video");
                                }
                            }
                        }
                    }
                    if (dataChannelOpened) {
                        distortionRegistry.report(dataChannel);
                    }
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

    private DataChannel.Init createDataChannelInit() {
        DataChannel.Init init = new DataChannel.Init();
        init.ordered = true;
        init.negotiated = true;
        init.id = 1;
        return init;
    }

    private void configureAudioTransceiver(RtpTransceiver audioTransceiver, MediaStreamAudioBuffer audioBuffer, MediaStream stream) {}

    private void configureVideoTransceiver(RtpTransceiver videoTransceiver, MediaStreamVideoBuffer videoBuffer, MediaStream stream) {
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
        if (this.dataChannelOpened) {
            for (int i = 2; i < 6 && i < localSdpSections.length; i++) {
                localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=msid:.*", "");
                if (i == 2) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:me:primary");
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=msid:me#primary " + (primaryPublication.getAudioTransceiver().getSender().track() != null ? primaryPublication.getAudioTransceiver().getSender().track().id() : "-"));
                }
                if (i == 3) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:me:primary");
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=msid:me#primary " + (primaryPublication.getVideoTransceiver().getSender().track() != null ? primaryPublication.getVideoTransceiver().getSender().track().id() : "-"));
                }
                if (i == 4) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:me:secondary");
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=msid:me#secondary " + (secondaryPublication.getAudioTransceiver().getSender().track() != null ? secondaryPublication.getAudioTransceiver().getSender().track().id() : "-"));
                }
                if (i == 5) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:me:secondary");
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=msid:me#secondary " + (secondaryPublication.getVideoTransceiver().getSender().track() != null ? secondaryPublication.getVideoTransceiver().getSender().track().id() : "-"));
                }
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
            for (int i = 6; i < localSdpSections.length; i++) {
                localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=msid:.*", "");
                localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=msid:- -");
                WebRtcSubscription subscription = subscriptions.get((i - 6) / 2);
                if (subscription.getAudioConsumer() != null && localSdpSections[i].startsWith("m=audio")) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:" + subscription.getAudioConsumer().getLabel().replace('#', ':'));
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=msid:.*", "\r\na=msid:" + subscription.getAudioConsumer().getLabel() + ' ' + subscription.getAudioTransceiver().getReceiver().track().id());
                }
                if (subscription.getVideoConsumer() != null && localSdpSections[i].startsWith("m=video")) {
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=mid:.*", "$0\r\na=label:" + subscription.getVideoConsumer().getLabel().replace('#', ':'));
                    localSdpSections[i] = localSdpSections[i].replaceFirst("\r\na=msid:.*", "\r\na=msid:" + subscription.getVideoConsumer().getLabel() + ' ' + subscription.getVideoTransceiver().getReceiver().track().id());
                    // FIXME: Since WebRTC provides no API for choosing maximum bitrate of the receiving video, we have to
                    // munge the offer SDP and add `b=TIAS` attribute for video section manually to set the maximum bitrate
                    // of the video which we are going to receive.
                    if (subscription.getVideoConsumer().getMaxVideoBitrate() < Integer.MAX_VALUE) {
                        localSdpSections[i] = localSdpSections[i] + "b=TIAS:" + subscription.getVideoConsumer().getMaxVideoBitrate() + "\r\n";
                    }
                }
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
                // have to remove all simulcast attributes from the answer SDP, if they were added to the offer SDP.
                if (!localSdpSections[i].contains("\r\na=simulcast")) {
                    remoteSdpSections[i] = remoteSdpSections[i].replaceAll("\r\na=(rid:[hml]|simulcast).*", "");
                }
                // FIXME: Any attempt to set remote SDP which contains `b=TIAS` line(s) in any `m=video` section (even
                // if it corresponds to receiving or video) forces WebRTC library to pause (for a while) medium & high
                // simulcast substreams of all videos which we are sending.
                remoteSdpSections[i] = remoteSdpSections[i].replaceAll("\r\nb=TIAS:.*", "");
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

    private String enableRedForOpus(String localSdp) {
        // FIXME: WebRTC library doesn't activate RED for Opus by default, so we have to activate it explicitly, but
        // since `setCodecPreferences` API isn't available in WebRTC library for Android, we have to munge the offer
        // SDP and change the order of codecs for all `a=audio` sections such that RED payload appears before Opus
        // payload in SDP. The code is that dump stupid because we know that there only two codecs (RED and Opus) are
        // enabled for transmitting audio in our WebRTC library and WebRTC library uses static payloads for them (`111`
        // for Opus and `63` for RED).
        return localSdp.replace("\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111 63\r\n", "\r\nm=audio 9 UDP/TLS/RTP/SAVPF 63 111\r\n");
    }

}
