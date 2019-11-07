package com.mind.api.sdk;

import android.util.Log;
import java9.util.function.Function;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;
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

import java.io.IOException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

// Thread-Safety: any public method can be called on any thread
class WebRtcSubscription {

    private static final String LOGGER_TAG = "MindSDK";

    private final MediaStream mediaStream = new MediaStream() {

        @Override
        public void close() {
            super.close();
            WebRtcSubscription.this.close();
        }

    };

    private final String subscribeURI;
    private final ConferenceContext context;

    private PeerConnection pc;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private Call httpPost;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;

    private volatile StreamingMode mode;

    WebRtcSubscription(String mediaURI, ConferenceContext context) {
        this.subscribeURI = mediaURI + "/subscribe";
        this.context = context;
        this.mode = new StreamingMode(false, false);
    }

    MediaStream getMediaStream() {
        return mediaStream;
    }

    StreamingMode getMode() {
        return mode;
    }

    void open(StreamingMode mode) {
        this.mode = mode;
        context.execute(() -> {
            Function<Exception, Void> recover = (exception) -> {
                Log.w(LOGGER_TAG, "WebRTC subscription to `" + subscribeURI + "` will be recovered in " + recoveryDelay + " seconds after a failure", exception);
                abort();
                recoveryFuture = context.schedule(() -> open(this.mode), this.recoveryDelay, TimeUnit.SECONDS);
                this.recoveryDelay = Math.min(this.recoveryDelay + 1, 10);
                return null;
            };
            try {
                if (this.pc == null) {
                    AtomicBoolean negotiationNeeded = new AtomicBoolean(true);
                    abort();
                    pc = MindSDK.createPeerConnection(new PeerConnection.Observer() {

                        @Override
                        public void onIceGatheringChange(PeerConnection.IceGatheringState iceGatheringState) {
                            if (iceGatheringState == PeerConnection.IceGatheringState.COMPLETE && negotiationNeeded.get()) {
                                context.execute(() -> {
                                    try {
                                        negotiationNeeded.set(false);
                                        JSONObject data = new JSONObject();
                                        data.put("type", "offer");
                                        data.put("sdp", pc.getLocalDescription().description);
                                        httpPost = context.newHttpPost(subscribeURI, data);
                                        httpPost.enqueue(new Callback() {

                                            @Override
                                            public void onResponse(Call call, Response response) {
                                                context.execute(() -> {
                                                    try (ResponseBody body = response.body()) {
                                                        if (response.isSuccessful()) {
                                                            final JSONObject dto = new JSONObject(body.string());
                                                            SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, dto.getString("sdp"));
                                                            pc.setRemoteDescription(new SdpObserver() {

                                                                @Override
                                                                public void onCreateSuccess(SessionDescription description) {}

                                                                @Override
                                                                public void onSetSuccess() {}

                                                                @Override
                                                                public void onCreateFailure(String error) {
                                                                    context.execute(() -> {
                                                                        recover.apply(new RuntimeException("Can't create remote session description: " + error));
                                                                    });
                                                                }

                                                                @Override
                                                                public void onSetFailure(String error) {
                                                                    context.execute(() -> {
                                                                        recover.apply(new RuntimeException("Can't set remote session description: " + error));
                                                                    });
                                                                }

                                                            }, description);
                                                        } else {
                                                            throw new IOException("Can't exchange session descriptions: " + response.code());
                                                        }
                                                    }
                                                    catch (Exception exception) {
                                                        recover.apply(exception);
                                                    }
                                                });
                                            }

                                            @Override
                                            public void onFailure(Call call, IOException exception) {
                                                context.execute(() -> {
                                                    if (!call.isCanceled()) {
                                                        recover.apply(exception);
                                                    }
                                                });
                                            }

                                        });
                                    } catch (JSONException exception) {
                                        recover.apply(exception);
                                    }
                                });
                            }
                        }

                        @Override
                        public void onConnectionChange(PeerConnection.PeerConnectionState connectionState) {
                            context.execute(() -> {
                                switch (connectionState) {
                                    case CONNECTED:
                                        recoveryDelay = 0;
                                        break;
                                    case FAILED:
                                        recover.apply(new RuntimeException("Connection failed"));
                                        break;
                                }
                            });
                        }

                        @Override
                        public void onRenegotiationNeeded() {
                            context.execute(() -> {
                                negotiationNeeded.set(true);
                                pc.createOffer(new SdpObserver() {

                                    @Override
                                    public void onCreateSuccess(SessionDescription description) {
                                        context.execute(() -> {
                                            pc.setLocalDescription(this, description);
                                        });
                                    }

                                    @Override
                                    public void onSetSuccess() {
                                        context.execute(() -> {
                                            if (pc.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE) {
                                                onIceGatheringChange(PeerConnection.IceGatheringState.COMPLETE);
                                            }
                                        });
                                    }

                                    @Override
                                    public void onCreateFailure(String error) {
                                        context.execute(() -> {
                                            recover.apply(new RuntimeException("Can't create local session description: " + error));
                                        });
                                    }

                                    @Override
                                    public void onSetFailure(String error) {
                                        context.execute(() -> {
                                            recover.apply(new RuntimeException("Can't set local session description: " + error));
                                        });
                                    }

                                }, new MediaConstraints());
                            });
                        }

                        @Override
                        public void onAddTrack(RtpReceiver rtpReceiver, org.webrtc.MediaStream[] mediaStreams) {}

                        @Override
                        public void onSignalingChange(PeerConnection.SignalingState signalingState) {}

                        @Override
                        public void onIceConnectionChange(PeerConnection.IceConnectionState iceConnectionState) {}

                        @Override
                        public void onIceConnectionReceivingChange(boolean b) {}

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
                    audioTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                    videoTransceiver = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.INACTIVE));
                }
                if (mode.isAudio()) {
                    audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                    audioTransceiver.getReceiver().track().setEnabled(false);
                    mediaStream.setAudioTrack((AudioTrack) audioTransceiver.getReceiver().track());
                } else {
                    audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    mediaStream.setAudioTrack(null);
                }
                if (mode.isVideo()) {
                    videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
                    mediaStream.setVideoTrack((VideoTrack) videoTransceiver.getReceiver().track());
                } else {
                    videoTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                    mediaStream.setVideoTrack(null);
                }
            } catch (Exception exception) {
                recover.apply(exception);
            }
        });
    }

    void close() {
        mode = new StreamingMode(false, false);
        context.execute(() -> {
            abort();
            this.recoveryDelay = 0;
        });
    }

    private void abort() {
        if (pc != null) {
            pc.dispose();
            pc = null;
            audioTransceiver = null;
            videoTransceiver = null;
        }
        if (httpPost != null) {
            httpPost.cancel();
            httpPost = null;
        }
        mediaStream.setAudioTrack(null); // It seems that `pc.dispose()` is also disposing all the
        mediaStream.setVideoTrack(null); // tracks, so there is no need to dispose them explicitly.
        if (recoveryFuture != null) {
            recoveryFuture.cancel(false);
            recoveryFuture = null;
        }
    }

}
