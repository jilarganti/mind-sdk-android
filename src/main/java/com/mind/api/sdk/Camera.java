package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraMetadata;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.webrtc.Camera2Capturer;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.EglBase;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Camera class is used for representing all cameras of the Android device. Android OS doesn't allow capturing multiple
 * cameras simultaneously, that's why Mind Android SDK represents all cameras with a single {@link Camera#setFacing(int)
 * multi-facing} instance of Camera class that can be got with {@link MindSDK#getCamera() getCamera} method of {@link
 * MindSDK} class. Camera class implements {@link MediaStreamVideoSupplier} interface, so it can be used as a source of
 * video for local {@link MediaStream}.
 *
 * <pre>
 * Camera camera = MindSDK.getCamera();
 * camera.setResolution(1280, 720);
 * camera.setFps(25);
 * camera.setFacing(CameraMetadata.LENS_FACING_FRONT);
 * MediaStream myStream = MindSDK.createMediaStream(null, camera);
 * me.setMediaStream(myStream);
 * camera.acquire().exceptionally((exception) -> {
 *     Log.e("MyApplication", "Camera can't be acquired", exception);
 *     return null;
 * });
 * </pre>
 */
@MainThread
public class Camera implements MediaStreamVideoSupplier {

    private static final String LOGGER_TAG = "MindSDK";

    private final Set<MediaStream> consumers = new HashSet<>();

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    private final EglBase.Context eglBaseContext;
    @Deprecated
    private final boolean autoAcquiring;

    private SurfaceTextureHelper surfaceTextureHelper;
    private Camera2Capturer cameraCapturer;
    private VideoSource videoSource;
    private VideoTrack videoTrack;

    private int facing = CameraMetadata.LENS_FACING_FRONT;
    private int width = 640;
    private int height = 480;
    private int fps = 30;

    Camera(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
        this.autoAcquiring = false;
    }

    @Deprecated
    Camera(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext, int facing) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
        this.facing = facing;
        this.autoAcquiring = true;
    }

    /**
     * Sets the facing (i.e. the actual camera device) which the camera should use for capturing video. The facing can
     * be set at any moment regardless whether the camera is acquired or not.
     *
     * @param facing The facing which the camera should use for capturing video.
     */
    public void setFacing(int facing) {
        if (facing != CameraMetadata.LENS_FACING_FRONT && facing != CameraMetadata.LENS_FACING_BACK) {
            throw new IllegalArgumentException("Invalid facing value: " + facing);
        }
        if (this.facing != facing) {
            this.facing = facing;
            if (cameraCapturer != null) {
                cameraCapturer.switchCamera(new CameraVideoCapturer.CameraSwitchHandler() {

                    @Override
                    public void onCameraSwitchDone(boolean facingFront) {
                        new Handler(Looper.getMainLooper()).post(() -> { // TODO: Main looper shouldn't be used directly
                            if (Camera.this.facing != (facingFront ? CameraMetadata.LENS_FACING_FRONT : CameraMetadata.LENS_FACING_BACK) && cameraCapturer != null) {
                                cameraCapturer.switchCamera(this);
                            }
                        });
                    }

                    @Override
                    public void onCameraSwitchError(String errorDescription) {}

                });
            }
        }
    }

    /**
     * Sets resolution which the camera should use for capturing video. The resolution can be set at any moment
     * regardless whether the camera is acquired or not.
     *
     * @param width The width which the camera should use for capturing video.
     * @param height The height which the camera should use for capturing video.
     */
    public void setResolution(int width, int height) {
        if (width <= 0) {
            throw new IllegalArgumentException("Invalid width value: " + width);
        }
        if (height <= 0) {
            throw new IllegalArgumentException("Invalid height value: " + height);
        }
        if (this.width != width || this.height != height) {
            this.width = width;
            this.height = height;
            if (cameraCapturer != null) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    /**
     * Sets frame rate which the camera should use for capturing video. The frame rate can be set at any moment
     * regardless whether the camera is acquired or not.
     *
     * @param fps The frame rate which the camera should use for capturing video.
     */
    public void setFps(int fps) {
        if (fps <= 0) {
            throw new IllegalArgumentException("Invalid fps value: " + fps);
        }
        if (this.fps != fps) {
            this.fps = fps;
            if (cameraCapturer != null) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    /**
     * Starts camera capturing. This is an asynchronous operation which assumes acquiring the underlying camera device
     * and distributing camera's video among all {@link MediaStream consumers}. This method returns a {@link
     * CompletableFuture} that completes (on the main thread) with either no value (if the camera capturing starts
     * successfully) or an exception (if there is no permission to access the camera or if the camera was unplugged).
     * If the camera capturing has been already started, this method returns already completed {@link
     * CompletableFuture}.
     *
     * @return The completable future that completes (on the main thread) with either no value or an exception.
     */
    public CompletableFuture<Void> acquire() {
        if (videoTrack != null) {
            return CompletableFuture.completedFuture(null);
        }
        if (application.checkPermission(Manifest.permission.CAMERA, android.os.Process.myPid(), Process.myUid()) != PackageManager.PERMISSION_GRANTED) {
            return CompletableFuture.failedFuture(new SecurityException("Can't acquire camera: permission denied"));
        }
        surfaceTextureHelper = SurfaceTextureHelper.create(UUID.randomUUID().toString(), eglBaseContext);
        cameraCapturer = new Camera2Capturer(application, findCamera(), null);
        videoSource = peerConnectionFactory.createVideoSource(false);
        cameraCapturer.initialize(surfaceTextureHelper, application, videoSource.getCapturerObserver());
        cameraCapturer.startCapture(width, height, fps);
        videoTrack = peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), videoSource);
        fireVideoTrack(videoTrack);
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Stops camera capturing. This is a synchronous operation which assumes revoking the previously distributed
     * camera's video and releasing the underlying camera device. The stopping is idempotent: the method does nothing
     * if the camera is not acquired.
     */
    public void release() {
        if (videoTrack != null) {
            fireVideoTrack(null);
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

    @Override
    public void addVideoConsumer(MediaStream consumer) {
        if (autoAcquiring && consumers.isEmpty()) {
            Log.e(LOGGER_TAG, "You are using Camera in auto-acquiring mode which is considered deprecated, instead you should switch to manual acquiring mode (call `setAutoAcquiring(false)`) and call `acquire()` and `release()` on your own");
            acquire();
        }
        if (consumers.add(consumer)) {
            consumer.onVideoTrack(videoTrack);
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (consumers.remove(consumer)) {
            consumer.onVideoTrack(null);
        }
        if (autoAcquiring && consumers.isEmpty()) {
            release();
        }
    }

    private void fireVideoTrack(VideoTrack videoTrack) {
        for (MediaStream consumer : consumers) {
            consumer.onVideoTrack(videoTrack);
        }
    }

    private String findCamera() {
        Camera2Enumerator cameraEnumerator = new Camera2Enumerator(application);
        String[] ids = cameraEnumerator.getDeviceNames();
        for (String id : ids) {
            if (facing == CameraMetadata.LENS_FACING_FRONT && cameraEnumerator.isFrontFacing(id) || facing == CameraMetadata.LENS_FACING_BACK && cameraEnumerator.isBackFacing(id)) {
                return id;
            }
        }
        throw new RuntimeException("Camera with facing " + (facing == CameraMetadata.LENS_FACING_FRONT? "front" : "back") + " not found");
    }

}
