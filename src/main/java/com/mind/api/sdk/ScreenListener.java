package com.mind.api.sdk;

import androidx.annotation.MainThread;

/**
 * ScreenListener {@link Screen#setListener(ScreenListener) can be used} for getting notifications of all events
 * related to the {@link Screen}. For example, if the screen has been acquired and the user tapped the red "chip" in
 * the status bar, then {@link ScreenListener#onScreenReleasedForcibly(Screen) onScreenReleasedForcibly} method of the
 * listener would be called.
 */
@MainThread
public interface ScreenListener {

    /**
     * This method is called when the acquired screen is released forcibly. This would happen if the user tapped the
     * red "chip" in the status bar.
     *
     * @param screen The screen which was released forcibly.
     */
    void onScreenReleasedForcibly(Screen screen);

}
