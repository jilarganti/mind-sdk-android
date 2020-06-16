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

import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@MainThread
class WebRtcPublication implements MediaStreamAudioConsumer, MediaStreamVideoConsumer {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: immutable references to thread-safe objects
    private final String publishURI;
    private final String unpublishURI;

    // Thread-Safety: all methods of `context` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceContext context;

    // Thread-Safety: accessed on the main thread only
    private PeerConnection pc;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private Call httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;
    private AudioTrack audioTrack;
    private VideoTrack videoTrack;
    private MediaStream stream;
    private boolean destroyed;

    WebRtcPublication(ConferenceContext context, String mediaURI) {
        this.publishURI = mediaURI + "/publish";
        this.unpublishURI = mediaURI + "/unpublish";
        this.context = context;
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
                stream.addAudioConsumer(this);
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
        this.audioTrack = null;
        this.videoTrack = null;
        if (this.stream != null) {
            this.stream.removeAudioConsumer(this);
            this.stream.removeVideoConsumer(this);
            this.stream = null;
        }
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
                                        context.newHttpPost(publishURI, requestDTO, httpPost -> WebRtcPublication.this.httpPost = httpPost).thenAccept((responseDTO) -> {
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
            context.newHttpPost(unpublishURI, new JSONObject(), httpPost -> WebRtcPublication.this.httpPost = httpPost);
        }
        recoveryDelay = 0;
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
    }

}
