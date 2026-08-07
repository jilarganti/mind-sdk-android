package com.mind.api.sdk;

import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ResultReceiver;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.webrtc.EglBase;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.ScreenCapturerAndroid;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The {@code Screen} class represents the screen of an Android device. It allows {@link #acquire() capturing} the
 * content of the entire screen. The {@code Screen} class implements the {@link MediaStreamVideoSupplier} interface, so
 * it can be used as a source of video for a local {@link MediaStream}. Each Android device has a single screen, that's
 * why there is only one instance of the {@code Screen} class which can be got with the {@link
 * DeviceRegistry#getScreen() getScreen} method of the {@link DeviceRegistry} class.
 *
 * <pre>
 * DeviceRegistry deviceRegistry = MindSDK.getDeviceRegistry();
 * Screen screen = deviceRegistry.getScreen();
 * screen.setMaxResolution(1080, 2400);
 * screen.setMaxBitrate(5000000);
 * MediaStream mySecondaryStream = MindSDK.createMediaStream(null, screen);
 * me.setSecondaryMediaStream(mySecondaryStream);
 * screen.acquire().exceptionally((exception) -> {
 *     Log.e("MyApplication", "Screen can't be acquired", exception);
 *     return null;
 * });
 * </pre>
 *
 * Screen capturing in Android requires a highly regulated
 * <a href="https://developer.android.com/reference/android/Manifest.permission#FOREGROUND_SERVICE_MEDIA_PROJECTION">Media Projection Foreground Service</a>,
 * that's why if you want to capture the content of the screen with the {@code Screen} class, you must add the following
 * lines to {@code AndroidManifest.xml} file of your application:
 *
 * <pre>
 * &lt;uses-permission android:name="android.permission.FOREGROUND_SERVICE" /&gt;
 * &lt;uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" /&gt;
 * </pre>
 */
@MainThread
public class Screen implements MediaStreamVideoSupplier {

    public final static String FOREGROUND_SERVICE_STARTED_RECEIVER = ForegroundService.class.getCanonicalName();

    private final Set<MediaStream> consumers = new HashSet<>();

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    private final EglBase.Context eglBaseContext;

    private DisplayManager displayManager;
    private DisplayManager.DisplayListener displayListener;
    private SurfaceTextureHelper surfaceTextureHelper;
    private VideoSource videoSource;
    private ScreenCapturerAndroid screenCapturer;
    private VideoTrack videoTrack;
    private CompletableFuture<Void> acquiringFuture;

    private int maxWidth;
    private int maxHeight;
    private double scale = 1.0;
    private int maxBitrate = 1000000;
    private int adaptivity = 1;
    private ScreenListener listener;
    private Intent foregroundServiceIntent;

    Screen(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
        this.foregroundServiceIntent = new Intent(application, ForegroundService.class);
        DisplayMetrics displayMetrics = new DisplayMetrics();
        ((WindowManager) application.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getMetrics(displayMetrics);
        maxWidth = displayMetrics.widthPixels;
        maxHeight = displayMetrics.heightPixels;
    }

    /**
     * Sets the maximum resolution of the screen. The maximum resolution of the screen is width and height which the
     * screen video can't exceed. The maximum resolution can be changed at any moment regardless whether the screen is
     * acquired or not.
     *
     * @param maxWidth The maximum width of the screen.
     * @param maxHeight The maximum height of the screen.
     */
    public void setMaxResolution(int maxWidth, int maxHeight) {
        if (maxWidth <= 0) {
            throw new IllegalArgumentException("Invalid maxWidth value: " + maxWidth);
        }
        if (maxHeight <= 0) {
            throw new IllegalArgumentException("Invalid maxHeight value: " + maxHeight);
        }
        if (this.maxWidth != maxWidth || this.maxHeight != maxHeight) {
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            if (videoTrack != null) {
                screenCapturer.changeCaptureFormat(this.maxWidth, this.maxHeight, 0);
                fireVideoBuffer();
            }
        }
    }

    /**
     * Sets the maximum bitrate of the screen. The maximum bitrate of the screen is a number of bits which each second
     * of video from the screen should not exceed while being transmitting over the network. The maximum bitrate can be
     * changed at any moment regardless whether the screen is acquired or not.
     *
     * @param maxBitrate The maximum bitrate of the screen.
     */
    public void setMaxBitrate(int maxBitrate) {
        if (maxBitrate <= 100000) {
            throw new IllegalArgumentException("Invalid maxBitrate value: " + maxBitrate);
        }
        if (this.maxBitrate != maxBitrate) {
            this.maxBitrate = maxBitrate;
            if (videoTrack != null) {
                fireVideoBuffer();
            }
        }
    }

    /**
     * Sets the listener which should be notified of all events related to the screen. The listener can be changed at
     * any moment regardless whether the screen is acquired or not.
     *
     * @param listener The listener which should be notified of all events related to the screen.
     */
    public void setListener(ScreenListener listener) {
        this.listener = listener;
    }

    /**
     * Sets the foreground service intent. The foreground service intent is an {@link Intent} for launching a custom
     * foreground service instead of the default one. A foreground service is required by the Android operating system
     * to maintain the media projection session and display an ongoing notification to the user while the screen is
     * being captured. The custom foreground service must be declared with the
     * {@code android:foregroundServiceType="mediaProjection"} attribute in the {@code AndroidManifest.xml} file, and
     * it must trigger the {@link ResultReceiver} (passed as an extra under the
     * {@link Screen#FOREGROUND_SERVICE_STARTED_RECEIVER} name) immediately after calling
     * {@link Service#startForeground(int, Notification, int) startForeground} method. The foreground service intent
     * can be changed only if the screen is not acquired.
     *
     * @param foregroundServiceIntent The foreground service intent.
     */
    public void setForegroundServiceIntent(Intent foregroundServiceIntent) {
        if (acquiringFuture != null) {
            throw new IllegalStateException("Can't change foregroundServiceIntent on the fly");
        }
        this.foregroundServiceIntent = foregroundServiceIntent;
    }

    /**
     * Starts screen capturing. This is an asynchronous operation which assumes prompting the user to confirm screen
     * capturing and distributing the video with the content of the screen among all {@link MediaStream consumers}.
     * This method returns a {@link CompletableFuture} that completes (on the main thread) with either no value (if the
     * screen capturing starts successfully) or an exception (if the user dismissed screen capturing). If the screen
     * capturing has been already started, this method returns already completed {@link CompletableFuture}.
     *
     * @return The completable future that completes (on the main thread) with either no value or an exception.
     */
    public CompletableFuture<Void> acquire() {
        if (acquiringFuture == null) {
            acquiringFuture = new CompletableFuture<>();
            ResultReceiver receiver = new ResultReceiver(new Handler(Looper.getMainLooper())) {

                @Override
                protected void onReceiveResult(int resultCode, Bundle resultData) {
                    if (resultCode == Activity.RESULT_OK && resultData != null) {
                        Intent mediaProjectionPermissionResultData = resultData.getParcelable(PermissionActivity.class.getCanonicalName());
                        ResultReceiver receiver = new ResultReceiver(new Handler(Looper.getMainLooper())) {

                            @Override
                            protected void onReceiveResult(int resultCode, Bundle resultData) {
                                surfaceTextureHelper = SurfaceTextureHelper.create(UUID.randomUUID().toString(), eglBaseContext);
                                videoSource = peerConnectionFactory.createVideoSource(false);
                                screenCapturer = new ScreenCapturerAndroid(mediaProjectionPermissionResultData, new MediaProjection.Callback() {

                                    @Override
                                    public void onCapturedContentResize(int width, int height) {
                                        new Handler(Looper.getMainLooper()).post(() -> {
                                            if (screenCapturer != null) {
                                                screenCapturer.changeCaptureFormat(width, height, 0);
                                            }
                                        });
                                    }

                                    @Override
                                    public void onStop() {
                                        new Handler(Looper.getMainLooper()).post(() -> {
                                            if (listener != null) {
                                                release();
                                                listener.onScreenReleasedForcibly(Screen.this);
                                            }
                                        });
                                    }

                                });
                                displayListener = new DisplayManager.DisplayListener() {

                                    @Override
                                    public void onDisplayChanged(int displayId) {
                                        if (displayId == Display.DEFAULT_DISPLAY && screenCapturer != null && displayManager != null) {
                                            Display defaultDisplay = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
                                            if (defaultDisplay != null) {
                                                int rotation = defaultDisplay.getRotation();
                                                if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180) {
                                                    screenCapturer.changeCaptureFormat(maxWidth, maxHeight, 0);
                                                } else {
                                                    screenCapturer.changeCaptureFormat(maxHeight, maxWidth, 0);
                                                }
                                            }
                                        }
                                    }

                                    @Override
                                    public void onDisplayAdded(int displayId) {}

                                    @Override
                                    public void onDisplayRemoved(int displayId) {}

                                };
                                displayManager = (DisplayManager) application.getSystemService(Context.DISPLAY_SERVICE);
                                displayManager.registerDisplayListener(displayListener, new Handler(Looper.getMainLooper()));
                                screenCapturer.initialize(surfaceTextureHelper, application, videoSource.getCapturerObserver());
                                screenCapturer.startCapture(maxWidth, maxHeight, 0);
                                videoTrack = peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), videoSource);
                                fireVideoBuffer();
                                acquiringFuture.complete(null);
                            }

                        };
                        foregroundServiceIntent.putExtra(FOREGROUND_SERVICE_STARTED_RECEIVER, receiver);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            application.startForegroundService(foregroundServiceIntent);
                        } else {
                            application.startService(foregroundServiceIntent);
                        }
                    } else {
                        acquiringFuture.completeExceptionally(new RuntimeException("Screen capturing was declined"));
                        acquiringFuture = null;
                    }
                }

            };
            Intent intent = new Intent(application, PermissionActivity.class);
            intent.putExtra(PermissionActivity.class.getCanonicalName(), receiver);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            application.startActivity(intent);
        }
        return acquiringFuture;
    }

    /**
     * Stops screen capturing. This is a synchronous operation which assumes revoking previously distributed screen's
     * video. The stopping is idempotent: the method does nothing if the screen is not acquired, but it would fail if
     * it was called in the middle of acquisition.
     */
    public void release() {
        if (acquiringFuture != null && videoTrack == null) {
            throw new IllegalStateException("Can't release screen in the middle of acquisition");
        }
        if (displayManager != null && displayListener != null) {
            displayManager.unregisterDisplayListener(displayListener);
            displayManager = null;
            displayListener = null;
        }
        if (videoTrack != null) {
            for (MediaStream consumer : consumers) {
                consumer.onVideoBuffer(null);
            }
            videoTrack.dispose();
            videoTrack = null;
            screenCapturer.stopCapture();
            screenCapturer.dispose();
            screenCapturer = null;
            videoSource.dispose();
            videoSource = null;
            surfaceTextureHelper.dispose();
            surfaceTextureHelper = null;
            scale = 1.0;
            if (Objects.equals(foregroundServiceIntent.getComponent().getClassName(), ForegroundService.class.getName())) {
                application.stopService(foregroundServiceIntent);
            }
        }
        acquiringFuture = null;
    }

    @Override
    public void addVideoConsumer(MediaStream consumer) {
        consumers.add(consumer);
        if (videoTrack != null) {
            consumer.onVideoBuffer(new MediaStreamVideoBuffer(videoTrack, false, maxWidth, maxHeight, maxBitrate, adaptivity, scale));
        } else {
            consumer.onVideoBuffer(null);
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (consumers.remove(consumer)) {
            consumer.onVideoBuffer(null);
        }
    }

    private void fireVideoBuffer() {
        for (MediaStream consumer : consumers) {
            consumer.onVideoBuffer(new MediaStreamVideoBuffer(videoTrack, false, maxWidth, maxHeight, maxBitrate, adaptivity, scale));
        }
    }

    public static class PermissionActivity extends Activity {

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(manager.createScreenCaptureIntent(), 1000);
        }

        @Override
        protected void onActivityResult(int requestCode, int resultCode, Intent data) {
            ResultReceiver receiver = getIntent().getParcelableExtra(PermissionActivity.class.getCanonicalName());
            if (requestCode == 1000) {
                Bundle bundle = new Bundle();
                if (resultCode == RESULT_OK && data != null) {
                    bundle.putParcelable(PermissionActivity.class.getCanonicalName(), data);
                    receiver.send(Activity.RESULT_OK, bundle);
                } else {
                    receiver.send(Activity.RESULT_CANCELED, null);
                }
            }
            finish();
        }

    }

    public static class ForegroundService extends Service {

        private static final String NOTIFICATION_CHANNEL_ID = ForegroundService.class.getCanonicalName();
        private static final int NOTIFICATION_ID = ForegroundService.class.getCanonicalName().hashCode();

        @Override
        public void onCreate() {
            super.onCreate();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel serviceChannel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, "Screen Sharing", NotificationManager.IMPORTANCE_DEFAULT);
                NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (manager != null) {
                    manager.createNotificationChannel(serviceChannel);
                }
            }
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder = new Notification.Builder(this, NOTIFICATION_CHANNEL_ID);
            } else {
                builder = new Notification.Builder(this);
            }
            Notification notification = builder.setContentTitle("Your entire screen is currently being shared").setSmallIcon(getApplicationInfo().icon).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            ResultReceiver receiver = intent.getParcelableExtra(FOREGROUND_SERVICE_STARTED_RECEIVER);
            receiver.send(Activity.RESULT_OK, null);
            return START_NOT_STICKY;
        }

        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }

    }

}
