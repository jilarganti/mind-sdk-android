package com.mind.api.sdk;

import android.app.Application;
import android.content.Context;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnection.Observer;
import org.webrtc.PeerConnectionFactory;

import javax.annotation.concurrent.ThreadSafe;
import java.util.Collections;

@ThreadSafe
public class MindSDK {

    private static Context application;
    private static EglBase eglBase;
    private static PeerConnectionFactory peerConnectionFactory;

    private MindSDK() {}

    public static synchronized void prepare(Application application) {
        if (eglBase == null || peerConnectionFactory == null) {
            MindSDK.application = application;
            eglBase = EglBase.create();
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(application).createInitializationOptions());
            peerConnectionFactory = PeerConnectionFactory.builder().setOptions(new PeerConnectionFactory.Options())
                                                                   .setVideoEncoderFactory(new DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true))
                                                                   .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBase.getEglBaseContext())).createPeerConnectionFactory();
        }
    }

    public static synchronized void release() {
        peerConnectionFactory.dispose();
        eglBase.release();
    }

    static synchronized PeerConnection createPeerConnection(Observer observer) {
        return peerConnectionFactory.createPeerConnection(Collections.emptyList(), observer);
    }

    @Deprecated
    static synchronized PeerConnectionFactory getPeerConnectionFactory() {
        return peerConnectionFactory;
    }

    @Deprecated
    static synchronized EglBase getEglBase() {
        return eglBase;
    }

}
