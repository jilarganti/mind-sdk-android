# `class` Camera

Camera class is used for representing all cameras of the Android device. Android OS doesn't allow capturing multiple
cameras simultaneously, that's why Mind Android SDK represents all cameras with a single
[multi-facing](Camera.md#setfacingfacing) instance of Camera class that can be got with
[getCamera](MindSDK.md#static-getcamera) method of [MindSDK](MindSDK.md) class. Camera class implements
[MediaStreamVideoSupplier](MediaStreamVideoSupplier.md) interface, so it can be used as a source of video for local
[MediaStream](MediaStream.md).

```java
Camera camera = MindSDK.getCamera();
camera.setResolution(1280, 720);
camera.setFps(25);
camera.setFacing(CameraMetadata.LENS_FACING_FRONT);
MediaStream myStream = MindSDK.createMediaStream(null, camera);
me.setMediaStream(myStream);
camera.acquire().exceptionally((exception) -> {
    Log.e("MyApplication", "Camera can't be acquired", exception);
    return null;
});
```

## setFacing(facing)

Sets the facing (i.e. the actual camera device) which the camera should use for capturing video. The facing can be set
at any moment regardless whether the camera is acquired or not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;facing – The facing which the camera should use for capturing video.

## setResolution(width, height)

Sets resolution which the camera should use for capturing video. The resolution can be set at any moment regardless
whether the camera is acquired or not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;width – The width which the camera should use for capturing video.  
&nbsp;&nbsp;&nbsp;&nbsp;height – The height which the camera should use for capturing video.

## setFps(fps)

Sets frame rate which the camera should use for capturing video. The frame rate can be set at any moment regardless
whether the camera is acquired or not.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;fps – The frame rate which the camera should use for capturing video.

## acquire()

Starts camera capturing. This is an asynchronous operation which assumes acquiring the underlying camera device
and distributing camera's video among all [consumers](MediaStream.md). This method returns a `CompletableFuture` that
completes (on the main thread) with either no value (if the camera capturing starts successfully) or an exception (if
there is no permission to access the camera or if the camera was unplugged). If the camera capturing has been already
started, this method returns already completed `CompletableFuture`.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The completable future that completes (on the main thread) with either no value or an exception.

## release()

Stops camera capturing. This is a synchronous operation which assumes revoking the previously distributed
camera's video and releasing the underlying camera device. The stopping is idempotent: the method does nothing
if the camera is not acquired.
