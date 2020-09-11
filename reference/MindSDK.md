# `class` MindSDK

MindSDK class is the entry point of Mind Android SDK. It contains static methods for
[joining](#static-joinuri-token-listener) and [leaving](#static-exitconference) conferences, for getting
[camera](#static-getcamera) and [microphone](#static-getmicrophone), and for [creating local media
streams](#static-createmediastreamaudiosupplier-videosupplier). But before you can do all this, the SDK should be
initialized:

```java
public class MyApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        MindSDK.initialize(this);
        // Initialization of Mind SDK is completed, now you can participate in conferences.
    }

}
```

## `static` initialize(application)

Initializes Mind Android SDK. The initialization should be completed only once before calling any other method of the
MindSDK class.

## `static` getMicrophone()

Returns the [microphone](Microphone.md) of the Android device.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The microphone of the Android device.

## `static` getCamera()

Returns the [camera](Camera.md) of the Android device.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The camera of the Android device.

## `static` createMediaStream(audioSupplier, videoSupplier)

Creates [local media stream](MediaStream.md) with audio and video from the specified suppliers. The `null` value can be
passed instead of one of the suppliers to create audio-only or video-only media stream. Even if audio/video supplier
wasn't `null` it doesn't mean that the result media stream would automatically contain audio/video, e.g.
[Microphone](Microphone.md) (as a supplier of audio) and [Camera](Camera.md) (as a supplier of video) supply no audio
and no video, respectively, till they are acquired and after they were released.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;audioSupplier – The audio supplier or `null` to create video-only media stream.  
&nbsp;&nbsp;&nbsp;&nbsp;videoSupplier – The video supplier or `null` to create audio-only media stream.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The created media stream.

## `static` join(uri, token, listener)

Joins the conference on behalf of the participant with the specified token. The third argument is a listener which will
be notified about all the changes in the conference. The joining is an asynchronous operation, that's why this method
returns a `CompletableFuture` that completes (on the main thread) with either a [Conference](Conference.md) (if the
operation succeeded) or an exception (if the operation failed).

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;uri – The URI of the conference.  
&nbsp;&nbsp;&nbsp;&nbsp;token – The token of the participant on behalf of whom we are joining the conference.  
&nbsp;&nbsp;&nbsp;&nbsp;listener – The listener that should notifications about all the changes in the conference.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The completable future that completes (on the main thread) with either a
                        [Conference](Conference.md) or an exception.

## `static` exit(conference)

Leaves the conference if it has been [joined](#static-joinuri-token-listener). The
leaving is an idempotent synchronous operation. After the leaving the conference object itself and all other
objects related to the conference aren't functional.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;conference – The conference which we are leaving.
