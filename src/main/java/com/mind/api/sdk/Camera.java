package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.os.Process;
import android.support.annotation.AnyThread;
import org.webrtc.Camera2Capturer;
import org.webrtc.Camera2Enumerator;
import org.webrtc.EglBase;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.UUID;

@AnyThread
public class Camera {

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    private final EglBase.Context eglBaseContext;
    private final int facing;

    private SurfaceTextureHelper surfaceTextureHelper;
    private Camera2Capturer cameraCapturer;
    private VideoSource videoSource;
    private VideoTrack videoTrack;

    private int width = 640;
    private int height = 480;
    private int fps = 30;

    private int acquisitions;

    Camera(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext, int facing) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
        this.facing = facing;
    }

    public synchronized void setResolution(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public synchronized void setFps(int fps) {
        this.fps = fps;
    }

    synchronized void acquire() {
        if (acquisitions == 0) {
            if (application.checkPermission(Manifest.permission.CAMERA, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
                surfaceTextureHelper = SurfaceTextureHelper.create(UUID.randomUUID().toString(), eglBaseContext);
                cameraCapturer = findCamera(facing);
                videoSource = peerConnectionFactory.createVideoSource(false);
                cameraCapturer.initialize(surfaceTextureHelper, application, videoSource.getCapturerObserver());
                cameraCapturer.startCapture(width, height, fps);
                videoTrack = peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), videoSource);
            }
        }
        acquisitions++;
    }

    synchronized void release() {
        if (acquisitions == 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        acquisitions--;
        if (acquisitions == 0) {
            if (videoTrack != null) {
                videoTrack.dispose();
                videoTrack = null;
                cameraCapturer.dispose();
                cameraCapturer = null;
                videoSource.dispose();
                videoSource = null;
                surfaceTextureHelper.dispose();
                surfaceTextureHelper = null;
            }
        }
    }

    synchronized VideoTrack getVideoTrack() {
        return videoTrack;
    }

    private Camera2Capturer findCamera(int facing) {
        Camera2Enumerator cameraEnumerator = new Camera2Enumerator(application);
        String[] ids = cameraEnumerator.getDeviceNames();
        for (String id : ids) {
            if (facing == CameraCharacteristics.LENS_FACING_FRONT && cameraEnumerator.isFrontFacing(id)) {
                return new Camera2Capturer(application, id, null);
            }
            if (facing == CameraCharacteristics.LENS_FACING_BACK && cameraEnumerator.isBackFacing(id)) {
                return new Camera2Capturer(application, id, null);
            }
            if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL && !cameraEnumerator.isFrontFacing(id) && !cameraEnumerator.isFrontFacing(id)) {
                return new Camera2Capturer(application, id, null);
            }
        }
        throw new RuntimeException("Camera with facing `" + facing + "` not found");
    }

}
