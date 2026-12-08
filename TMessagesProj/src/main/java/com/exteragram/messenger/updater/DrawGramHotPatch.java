package com.exteragram.messenger.updater;

import android.content.Context;

/**
 * Contract implemented by hot-loadable DrawGram DEX/JAR extension modules.
 * Allows delivering new Kotlin/Java logic and fixes over OTA without rebuilding the base APK.
 */
public interface DrawGramHotPatch {
    String getPatchId();

    String getPatchVersion();

    void onLoad(Context context, DrawGramPatchBridge bridge);
}
