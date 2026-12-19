package com.exteragram.messenger.updater;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;

import com.exteragram.messenger.preferences.TgConfig;

import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import dalvik.system.DexClassLoader;

/**
 * Loads read-only hot-patch DEX/JAR bundles via DexClassLoader (compatible with Android 14+ DCL rules).
 */
public final class DrawGramHotPatchManager {
    private static final String DEFAULT_ENTRY_CLASS = "com.drawgram.hotpatch.HotPatchEntry";
    private static final String PATCH_DIR_NAME = "hotpatch";
    private static final String PATCH_FILE_NAME = "drawgram-hotpatch.jar";
    private static final String KEY_VERSION = "hotpatch_version";
    private static final String KEY_SHA256 = "hotpatch_sha256";
    private static final String KEY_ENTRY = "hotpatch_entry";

    private static final AtomicBoolean startupInitialized = new AtomicBoolean(false);
    private static volatile DrawGramHotPatch activePatch;

    private DrawGramHotPatchManager() {
    }

    public static void initOnStartup(Activity activity) {
        if (activity == null) {
            return;
        }
        DrawGramPatchBridge.getInstance().setCurrentActivity(activity);
        if (!startupInitialized.compareAndSet(false, true)) {
            return;
        }
        Context appContext = activity.getApplicationContext();
        File patchFile = getPatchFile(appContext);
        if (!patchFile.exists() || patchFile.length() == 0) {
            return;
        }
        String storedVersion = TgConfig.INSTANCE.getString(KEY_VERSION, "");
        if (isOutdatedPatchVersion(storedVersion, DrawGramOtaUpdater.BUILT_RELEASE_TAG)) {
            FileLog.d("DrawGramHotPatch clearing outdated patch " + storedVersion + " for build " + DrawGramOtaUpdater.BUILT_RELEASE_TAG);
            clearHotPatch(appContext);
            return;
        }
        String expectedSha = TgConfig.INSTANCE.getString(KEY_SHA256, "");
        String entryClass = TgConfig.INSTANCE.getString(KEY_ENTRY, DEFAULT_ENTRY_CLASS);
        try {
            loadPatchFile(appContext, patchFile, expectedSha, entryClass);
        } catch (Throwable e) {
            FileLog.e("DrawGramHotPatch startup load failed", e);
        }
    }

    public static String getActiveVersion() {
        DrawGramHotPatch current = activePatch;
        if (current != null && !TextUtils.isEmpty(current.getPatchVersion())) {
            return current.getPatchVersion();
        }
        return TgConfig.INSTANCE.getString(KEY_VERSION, "");
    }

    public static boolean installAndLoad(
            Context context,
            byte[] bytes,
            String version,
            String expectedSha256,
            String entryClass
    ) {
        if (context == null || bytes == null || bytes.length == 0) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        try {
            String actualSha = sha256Hex(bytes);
            if (!TextUtils.isEmpty(expectedSha256) && !actualSha.equalsIgnoreCase(expectedSha256.trim())) {
                FileLog.e("DrawGramHotPatch SHA-256 mismatch");
                return false;
            }
            File dir = getPatchDir(appContext);
            File tempFile = new File(dir, "drawgram-hotpatch.tmp");
            if (tempFile.exists()) {
                tempFile.setWritable(true);
                tempFile.delete();
            }
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                fos.write(bytes);
                fos.flush();
            }
            tempFile.setReadOnly();

            File finalFile = getPatchFile(appContext);
            if (finalFile.exists()) {
                finalFile.setWritable(true);
                finalFile.delete();
            }
            if (!tempFile.renameTo(finalFile)) {
                return false;
            }
            finalFile.setReadOnly();

            String targetEntry = TextUtils.isEmpty(entryClass) ? DEFAULT_ENTRY_CLASS : entryClass.trim();
            boolean loaded = loadPatchFile(appContext, finalFile, actualSha, targetEntry);
            if (loaded) {
                TgConfig.INSTANCE.putString(KEY_VERSION, version != null ? version.trim() : actualSha.substring(0, 8));
                TgConfig.INSTANCE.putString(KEY_SHA256, actualSha);
                TgConfig.INSTANCE.putString(KEY_ENTRY, targetEntry);
            }
            return loaded;
        } catch (Throwable e) {
            FileLog.e("DrawGramHotPatch install failed", e);
            return false;
        }
    }

    public static void clearHotPatch(Context context) {
        if (context == null) {
            return;
        }
        activePatch = null;
        DrawGramPatchBridge.getInstance().setOutgoingCommandInterceptor(null);
        TgConfig.INSTANCE.putString(KEY_VERSION, "");
        TgConfig.INSTANCE.putString(KEY_SHA256, "");
        TgConfig.INSTANCE.putString(KEY_ENTRY, "");
        File patchFile = getPatchFile(context.getApplicationContext());
        if (patchFile.exists()) {
            patchFile.setWritable(true);
            patchFile.delete();
        }
    }

    private static boolean loadPatchFile(Context appContext, File patchFile, String expectedSha, String entryClass) throws Exception {
        if (!patchFile.exists() || patchFile.length() == 0) {
            return false;
        }
        if (!TextUtils.isEmpty(expectedSha)) {
            String actualSha = sha256File(patchFile);
            if (!actualSha.equalsIgnoreCase(expectedSha.trim())) {
                FileLog.e("DrawGramHotPatch stored SHA-256 mismatch, clearing");
                clearHotPatch(appContext);
                return false;
            }
        }
        if (patchFile.canWrite()) {
            patchFile.setReadOnly();
        }
        File optDir = new File(appContext.getCodeCacheDir(), "hotpatch_oat");
        if (!optDir.exists()) {
            optDir.mkdirs();
        }
        String className = TextUtils.isEmpty(entryClass) ? DEFAULT_ENTRY_CLASS : entryClass.trim();
        DexClassLoader loader = new DexClassLoader(
                patchFile.getAbsolutePath(),
                optDir.getAbsolutePath(),
                null,
                DrawGramHotPatchManager.class.getClassLoader()
        );
        Class<?> clazz = loader.loadClass(className);
        Object instance = clazz.getDeclaredConstructor().newInstance();
        if (!(instance instanceof DrawGramHotPatch)) {
            return false;
        }
        DrawGramHotPatch patch = (DrawGramHotPatch) instance;
        activePatch = patch;
        patch.onLoad(appContext, DrawGramPatchBridge.getInstance());
        return true;
    }

    private static boolean isOutdatedPatchVersion(String patchVersion, String builtReleaseTag) {
        if (TextUtils.isEmpty(patchVersion) || TextUtils.isEmpty(builtReleaseTag)) {
            return false;
        }
        String pv = patchVersion.trim();
        String bv = builtReleaseTag.trim();
        if (pv.equalsIgnoreCase(bv)) {
            return true;
        }
        if (pv.startsWith("v") || pv.startsWith("V")) pv = pv.substring(1);
        if (bv.startsWith("v") || bv.startsWith("V")) bv = bv.substring(1);
        String[] pParts = pv.split("[.\\-]");
        String[] bParts = bv.split("[.\\-]");
        int len = Math.max(pParts.length, bParts.length);
        for (int i = 0; i < len; i++) {
            int pNum = i < pParts.length ? parseIntSafe(pParts[i]) : 0;
            int bNum = i < bParts.length ? parseIntSafe(bParts[i]) : 0;
            if (pNum < bNum) return true;
            if (pNum > bNum) return false;
        }
        return true;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static File getPatchDir(Context context) {
        File dir = new File(context.getFilesDir(), PATCH_DIR_NAME);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static File getPatchFile(Context context) {
        return new File(getPatchDir(context), PATCH_FILE_NAME);
    }

    private static String sha256File(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[16384];
        try (FileInputStream fis = new FileInputStream(file)) {
            int n;
            while ((n = fis.read(buf)) != -1) {
                digest.update(buf, 0, n);
            }
        }
        return toHex(digest.digest());
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return toHex(digest.digest(data));
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }
}
