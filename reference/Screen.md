# `class` Screen

The `Screen` class represents the screen of an Android device. It allows [capturing](#acquire) the content of the
entire screen. The `Screen` class implements the [MediaStreamVideoSupplier](MediaStreamVideoSupplier.md) interface, so
it can be used as a source of video for a local [MediaStream](MediaStream.md). Each Android device has a single screen,
that's why there is only one instance of the `Screen` class which can be got with the
[getScreen](DeviceRegistry.md#getscreen) method of the [DeviceRegistry](DeviceRegistry.md) class.

```java
DeviceRegistry deviceRegistry = MindSDK.getDeviceRegistry();
Screen screen = deviceRegistry.getScreen();
screen.setMaxResolution(1080, 2400);
screen.setMaxBitrate(5000000);
MediaStream mySecondaryStream = MindSDK.createMediaStream(null, screen);
me.setSecondaryMediaStream(mySecondaryStream);
screen.acquire().exceptionally((exception) -> {
    Log.e("MyApplication", "Screen can't be acquired", exception);
    return null;
});
 ```

Screen capturing in Android requires a highly regulated
[Media Projection Foreground Service](https://developer.android.com/reference/android/Manifest.permission#FOREGROUND_SERVICE_MEDIA_PROJECTION"),
that's why if you want to capture the content of the screen with the `Screen` class, you must add the following lines
to `AndroidManifest.xml` file of your application:

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" />
```

## setMaxResolution(maxWidth, maxHeight)

Sets the maximum resolution of the screen. The maximum resolution of the screen is width and height which the screen
video can't exceed. The maximum resolution can be changed at any moment regardless whether the screen is acquired or
not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;maxWidth – The maximum width of the screen.  
&nbsp;&nbsp;&nbsp;&nbsp;maxHeight – The maximum height of the screen.

## setMaxBitrate(maxBitrate)

Sets the maximum bitrate of the screen. The maximum bitrate of the screen is a number of bits which each second of
video from the screen should not exceed while being transmitting over the network. The maximum bitrate can be changed
at any moment regardless whether the screen is acquired or not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;maxBitrate – The maximum bitrate of the screen.

## setListener(listener)

Sets the listener which should be notified of all events related to the screen. The listener can be changed at any
moment regardless whether the screen is acquired or not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;listener – The listener which should be notified of all events related to the screen.

## setForegroundServiceIntent(foregroundServiceIntent)

Sets the foreground service intent. The foreground service intent is an `Intent` for launching a custom foreground
service instead of the default one. A foreground service is required by the Android operating system to maintain the
media projection session and display an ongoing notification to the user while the screen is being captured. The custom
foreground service must be declared with the `android:foregroundServiceType="mediaProjection"` attribute in the
`AndroidManifest.xml` file, and it must trigger the `ResultReceiver` (passed as an extra under the
`Screen.FOREGROUND_SERVICE_STARTED_RECEIVER` name) immediately after calling
[startForeground](https://developer.android.com/reference/android/app/Service#startForeground(int,%20android.app.Notification,%20int))
method. The foreground service intent can be changed only if the screen is not acquired.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;foregroundServiceIntent – The foreground service intent.

## acquire()

Starts screen capturing. This is an asynchronous operation which assumes prompting the user to confirm screen capturing
and distributing the video with the content of the screen among all [consumers](MediaStream.md). This method returns a
`CompletableFuture` that completes (on the main thread) with either no value (if the screen capturing starts
successfully) or an exception (if the user dismissed screen capturing). If the screen  capturing has been already
started, this method returns already completed `CompletableFuture`.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The completable future that completes (on the main thread) with either no value or an exception.

## release()

Stops screen capturing. This is a synchronous operation which assumes revoking previously distributed screen's video.
The stopping is idempotent: the method does nothing if the screen is not acquired, but it would fail if it was called
in the middle of acquisition.
