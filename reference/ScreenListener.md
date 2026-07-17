# `interface` ScreenListener

ScreenListener [can be used](Screen.md#setlistenerlistener) for getting notifications of all events related to the
[Screen](Screen.md). For example, if the screen has been acquired and the user tapped the red "chip" in the status bar,
then [onScreenReleasedForcibly](#onscreenreleasedforciblyscreen) method of the listener would be called.

## onScreenReleasedForcibly(screen)

This method is called when the acquired screen is released forcibly. This would happen if the user tapped the red
"chip" in the status bar.

**Parameters:**

&nbsp;&nbsp;&nbsp;&nbsp;screen – The screen which was released forcibly.
