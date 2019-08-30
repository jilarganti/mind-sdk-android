package com.mind.api.sdk;

import android.util.Log;
import java9.util.function.Function;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.DataChannel;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;

import java.io.IOException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

// Thread-Safety: any public method can be called on any thread
class WebRtcPublication {

    private static final String LOGGER_TAG = "MindSDK";

    // Thread-Safety: immutable references to thread-safe objects
    private final String publishURI;
    private final String unpublishURI;
    private final ConferenceContext context;

    // Thread-Safety: accessed only on the context thread
    private PeerConnection pc;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private Call httpCall;
    private RtpTransceiver audioTransceiver;
    private RtpTransceiver videoTransceiver;

    private volatile MediaStream mediaStream;

    WebRtcPublication(String mediaURI, ConferenceContext context) {
        this.publishURI = mediaURI + "/publish";
        this.unpublishURI = mediaURI + "/unpublish";
        this.context = context;
    }

    MediaStream getMediaStream() {
        return mediaStream;
    }

    void open(MediaStream mediaStream) {
        this.mediaStream = mediaStream;
        context.execute(() -> {
            Function<Exception, Void> recover = (exception) -> {
                Log.w(LOGGER_TAG, "WebRTC publication to `" + publishURI + "` will be recovered in " + recoveryDelay +  " seconds after a failure", exception);
                abort();
                recoveryFuture = context.schedule(() -> open(mediaStream), this.recoveryDelay, TimeUnit.SECONDS);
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
                                        data.put("candidates", new JSONArray());
                                        httpCall = context.newPostCall(publishURI, data);
                                        httpCall.enqueue(new Callback() {

                                            @Override
                                            public void onResponse(Call call, Response response) {
                                                context.execute(() -> {
                                                    try (ResponseBody body = response.body()) {
                                                        if (response.isSuccessful()) {
                                                            final JSONObject json = new JSONObject(body.string());
                                                            SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, json.getString("sdp"));
                                                            pc.setRemoteDescription(new SdpObserver() {

                                                                @Override
                                                                public void onCreateSuccess(SessionDescription description) {}

                                                                @Override
                                                                public void onSetSuccess() {
                                                                    context.execute(() -> {
                                                                        try {
                                                                            JSONArray candidates = json.getJSONArray("candidates");
                                                                            for (int i = 0; i < candidates.length(); i++) {
                                                                                JSONObject candidate = candidates.getJSONObject(i);
                                                                                pc.addIceCandidate(new IceCandidate(candidate.getString("sdpMid"), candidate.getInt("sdpMLineIndex"), candidate.getString("candidate")));
                                                                            }
                                                                        } catch (Exception exception) {
                                                                            recover.apply(exception);
                                                                        }
                                                                    });
                                                                }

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
                                                            throw new IOException("Can't GET conference: " + response.code());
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
                                MediaConstraints constraints = new MediaConstraints();
                                constraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"));
                                constraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"));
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

                                }, constraints);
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
                audioTransceiver.getSender().setTrack(mediaStream.getAudioTrack(), false);
                audioTransceiver.setDirection(mediaStream.getAudioTrack() != null ? RtpTransceiver.RtpTransceiverDirection.SEND_ONLY : RtpTransceiver.RtpTransceiverDirection.INACTIVE);
                videoTransceiver.getSender().setTrack(mediaStream.getVideoTrack(), false);
                videoTransceiver.setDirection(mediaStream.getVideoTrack() != null ? RtpTransceiver.RtpTransceiverDirection.SEND_ONLY : RtpTransceiver.RtpTransceiverDirection.INACTIVE);
            } catch (Exception exception) {
                recover.apply(exception);
            }
        });
    }

    void close(boolean explicitly) {
        mediaStream = null;
        context.execute(() -> {
            abort();
            if (explicitly) {
                httpCall = context.newPostCall(unpublishURI, new JSONObject());
                httpCall.enqueue(new Callback() {

                    @Override
                    public void onResponse(Call call, Response response) {
                        response.close();
                    }

                    @Override
                    public void onFailure(Call call, IOException exception) {}

                });
            }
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
        if (httpCall != null) {
            httpCall.cancel();
            httpCall = null;
        }
        if (recoveryFuture != null) {
            recoveryFuture.cancel(false);
            recoveryFuture = null;
        }
    }

}
