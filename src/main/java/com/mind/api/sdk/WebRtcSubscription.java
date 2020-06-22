package com.mind.api.sdk;

import android.os.AsyncTask;
import android.util.Log;
import androidx.annotation.MainThread;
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
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@MainThread
class WebRtcSubscription implements MediaStreamAudioSupplier, MediaStreamVideoSupplier {

    private static final String LOGGER_TAG = "MindSDK";

    private final Set<MediaStream> audioConsumers = new HashSet<>();
    private final Set<MediaStream> videoConsumers = new HashSet<>();

    // Thread-Safety: immutable references to thread-safe objects
    private final String subscribeURI;

    // Thread-Safety: all methods of `context` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceContext context;

    // Thread-Safety: accessed on the main thread only
    private boolean receiveAudio;
    private boolean receiveVideo;
    private PeerConnection pc;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private Call httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private AudioTrack audioTrack;
    private VideoTrack videoTrack;
    private boolean destroyed;

    WebRtcSubscription(ConferenceContext context, String mediaURI) {
        this.subscribeURI = mediaURI + "/subscribe";
        this.context = context;
        this.receiveAudio = true;
        this.receiveVideo = true;
    }

    void setConstraints(boolean receiveAudio, boolean receiveVideo) {
        if (this.receiveAudio != receiveAudio || this.receiveVideo != receiveVideo) {
            this.receiveAudio = receiveAudio;
            this.receiveVideo = receiveVideo;
            if (!audioConsumers.isEmpty() && receiveAudio || !videoConsumers.isEmpty() && receiveVideo) {
                acquire();
            } else {
                release();
            }
        }
    }

    void destroy() {
        destroyed = true;
        release();
        audioConsumers.clear();
        videoConsumers.clear();
    }

    @Override
    public void addAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            if (audioConsumers.add(consumer)) {
                if (audioConsumers.size() == 1 && receiveAudio) {
                    acquire();
                } else {
                    consumer.onAudioTrack(audioTrack);
                }
            }
        }
    }

    @Override
    public void removeAudioConsumer(MediaStream consumer) {
        if (!destroyed) {
            if (audioConsumers.remove(consumer)) {
                consumer.onAudioTrack(null);
                if (audioConsumers.isEmpty() && receiveAudio) {
                    if (videoConsumers.size() > 0 && receiveVideo) {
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
            if (videoConsumers.add(consumer)) {
                if (videoConsumers.size() == 1 && receiveVideo) {
                    acquire();
                } else {
                    consumer.onVideoTrack(videoTrack);
                }
            }
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (!destroyed) {
            if (videoConsumers.remove(consumer)) {
                consumer.onVideoTrack(null);
                if (videoConsumers.isEmpty() && receiveVideo) {
                    if (audioConsumers.size() > 0 && receiveAudio) {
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
            recoveryFuture = context.scheduleOnMainThread(this::acquire, recoveryDelay, TimeUnit.SECONDS);
            recoveryDelay = Math.min(recoveryDelay + 1, 10);
        };
        try {
            if (pc == null) {
                final AtomicReference<PeerConnection> PC = new AtomicReference<>();
                pc = MindSDK.createPeerConnection(new PeerConnection.Observer() {

                    @Override
                    public void onIceGatheringChange(PeerConnection.IceGatheringState iceGatheringState) {
                        context.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                if (iceGatheringState == PeerConnection.IceGatheringState.COMPLETE && pc.getLocalDescription() != null) {
                                    try {
                                        JSONObject requestDTO = new JSONObject().put("type", "offer").put("sdp", pc.getLocalDescription().description);
                                        context.newHttpPost(subscribeURI, requestDTO, httpPost -> WebRtcSubscription.this.httpPost = httpPost).thenAccept((responseDTO) -> {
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
                                                                context.executeOnMainThread(() -> {
                                                                    if (pc == PC.get()) {
                                                                        recover.accept(new RuntimeException("Can't create remote session description: " + error));
                                                                    }
                                                                });
                                                            }

                                                            @Override
                                                            public void onSetFailure(String error) {
                                                                context.executeOnMainThread(() -> {
                                                                    if (pc == PC.get()) {
                                                                        recover.accept(new RuntimeException("Can't set remote session description: " + error));
                                                                    }
                                                                });
                                                            }

                                                        }, description);
                                                    } catch (Exception exception) {
                                                        context.executeOnMainThread(() -> {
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
                        context.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                switch (connectionState) {
                                    case CONNECTED:
                                        recoveryDelay = 0;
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
                        context.executeOnMainThread(() -> {
                            if (pc == PC.get()) {
                                pc.createOffer(new SdpObserver() {

                                    @Override
                                    public void onCreateSuccess(SessionDescription description) {
                                        context.executeOnMainThread(() -> {
                                            AsyncTask.execute(() -> {
                                                if (pc == PC.get()) {
                                                    pc.setLocalDescription(this, description);
                                                }
                                            });
                                        });
                                    }

                                    @Override
                                    public void onSetSuccess() {
                                        context.executeOnMainThread(() -> {
                                            if (pc == PC.get()) {
                                                if (pc.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE) {
                                                    onIceGatheringChange(PeerConnection.IceGatheringState.COMPLETE);
                                                }
                                            }
                                        });
                                    }

                                    @Override
                                    public void onCreateFailure(String error) {
                                        context.executeOnMainThread(() -> {
                                            if (pc == PC.get()) {
                                                recover.accept(new RuntimeException("Can't create local session description: " + error));
                                            }
                                        });
                                    }

                                    @Override
                                    public void onSetFailure(String error) {
                                        context.executeOnMainThread(() -> {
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
            }
            if (!audioConsumers.isEmpty() && receiveAudio) {
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                fireAudioTrack((AudioTrack) audioTransceiver.getReceiver().track());
            } else {
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                fireAudioTrack(null);
            }
            if (!videoConsumers.isEmpty() && receiveVideo) {
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                fireVideoTrack((VideoTrack) videoTransceiver.getReceiver().track());
            } else {
                videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                fireVideoTrack(null);
            }
        } catch (Exception exception) {
            recover.accept(exception);
        }
    }

    private void release() {
        abort();
        recoveryDelay = 0;
    }

    private void fireAudioTrack(AudioTrack audioTrack) {
        if (this.audioTrack != audioTrack) {
            this.audioTrack = audioTrack;
            for (MediaStream consumer : audioConsumers) {
                consumer.onAudioTrack(audioTrack);
            }
        }
    }

    private void fireVideoTrack(VideoTrack videoTrack) {
        if (this.videoTrack != videoTrack) {
            this.videoTrack = videoTrack;
            for (MediaStream consumer : videoConsumers) {
                consumer.onVideoTrack(videoTrack);
            }
        }
    }

    private void abort() {
        fireAudioTrack(null);
        fireVideoTrack(null);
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
    }

}
