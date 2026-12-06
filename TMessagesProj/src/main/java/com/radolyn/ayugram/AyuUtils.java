package com.radolyn.ayugram;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Pair;

import androidx.core.graphics.ColorUtils;

import com.exteragram.messenger.utils.text.LocaleUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.ArrayList;

public class AyuUtils {
    private static final char[] chars = "abcdefghijklmnopqrstuvwxyz1234567890".toCharArray();
    private static final SecureRandom random = new SecureRandom();

    public static String generateRandomString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars[random.nextInt(chars.length)]);
        }
        return sb.toString();
    }

    public static File getAttachmentsDirectory() {
        File base = FileLoader.getDirectory(FileLoader.MEDIA_DIR_FILES);
        if (base == null) {
            base = ApplicationLoader.getFilesDirFixed();
        }
        File dir = new File(base, "Saved Attachments");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static String getFilename(TLRPC.Document doc, File attachFile) {
        String name = FileLoader.getDocumentFileName(doc);
        if (TextUtils.isEmpty(name) && attachFile != null) {
            name = attachFile.getName();
        }
        if (TextUtils.isEmpty(name)) {
            name = "file_" + System.currentTimeMillis();
        }
        return name;
    }

    public static String getReadableFilename(String name) {
        if (TextUtils.isEmpty(name)) {
            return "file";
        }
        int at = name.lastIndexOf('@');
        if (at != -1) {
            return name.substring(0, at);
        }
        return name;
    }

    public static String getExtension(String filename) {
        if (TextUtils.isEmpty(filename)) {
            return "";
        }
        int idx = filename.lastIndexOf('.');
        return idx != -1 ? filename.substring(idx) : "";
    }

    public static String removeExtension(String filename) {
        if (TextUtils.isEmpty(filename)) {
            return "";
        }
        int idx = filename.lastIndexOf('.');
        return idx != -1 ? filename.substring(0, idx) : filename;
    }

    public static boolean copyFile(File src, File dst) {
        if (src == null || dst == null || !src.exists()) {
            return false;
        }
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            out.flush();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static Pair<Integer, Integer> extractImageSizeFromName(String path) {
        if (TextUtils.isEmpty(path)) {
            return new Pair<>(0, 0);
        }
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, options);
            if (options.outWidth > 0 && options.outHeight > 0) {
                return new Pair<>(options.outWidth, options.outHeight);
            }
        } catch (Throwable ignored) {
        }
        return new Pair<>(0, 0);
    }

    public static Pair<Integer, Integer> extractImageSizeFromFile(String path) {
        Pair<Integer, Integer> img = extractImageSizeFromName(path);
        if (img.first > 0 && img.second > 0) {
            return img;
        }
        MediaMetadataRetriever retriever = null;
        try {
            retriever = new MediaMetadataRetriever();
            retriever.setDataSource(path);
            String w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (w != null && h != null) {
                return new Pair<>(Utilities.parseInt(w), Utilities.parseInt(h));
            }
        } catch (Throwable ignored) {
        } finally {
            if (retriever != null) {
                try {
                    retriever.release();
                } catch (Throwable ignored) {
                }
            }
        }
        return new Pair<>(0, 0);
    }

    public static int darkenColor(int color, float factor) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        hsl[2] = Math.max(0f, Math.min(1f, hsl[2] * factor));
        return ColorUtils.HSLToColor(hsl);
    }

    public static CharSequence htmlToString(String text) {
        if (TextUtils.isEmpty(text)) {
            return "";
        }
        return LocaleUtils.formatWithURLs(AndroidUtilities.replaceTags(text));
    }

    public static boolean isMediaDownloadable(MessageObject msg, boolean isSecret) {
        if (msg == null || msg.messageOwner == null || msg.messageOwner.media == null) {
            return false;
        }
        if (msg.isPhoto() || msg.isVideo() || msg.isVoice() || msg.isRoundVideo() || msg.isMusic() || msg.isDocument() || msg.isGif()) {
            return true;
        }
        return isSecret && (msg.messageOwner.media.photo != null || msg.messageOwner.media.document != null);
    }

    public static long getDialogId(TLRPC.Message msg) {
        if (msg == null) {
            return 0;
        }
        return MessageObject.getDialogId(msg);
    }

    public static long getMinRealId(ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        long min = Integer.MAX_VALUE;
        for (MessageObject msg : messages) {
            if (msg != null && msg.getId() > 0 && msg.getId() < min) {
                min = msg.getId();
            }
        }
        return min;
    }

    public static void shiftEntities(TLRPC.Message msg, int offset) {
        if (msg == null || msg.entities == null || offset == 0) {
            return;
        }
        for (TLRPC.MessageEntity entity : msg.entities) {
            entity.offset += offset;
        }
    }

    public static String shortify(String text, int maxLength) {
        if (TextUtils.isEmpty(text) || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, Math.max(0, maxLength - 1)) + "…";
    }

    public static String getPackageName() {
        return ApplicationLoader.applicationContext != null
                ? ApplicationLoader.applicationContext.getPackageName()
                : AyuConstants.PACKAGE_NAME;
    }

    public static String getDeviceName() {
        return android.os.Build.MODEL;
    }

    public static void killApplication(Activity activity) {
        try {
            Intent intent = ApplicationLoader.applicationContext.getPackageManager()
                    .getLaunchIntentForPackage(getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                ApplicationLoader.applicationContext.startActivity(intent);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (activity != null) {
            activity.finishAffinity();
        }
        android.os.Process.killProcess(android.os.Process.myPid());
        System.exit(0);
    }

    public static void openUrl(Activity activity, String url) {
        if (activity == null || TextUtils.isEmpty(url)) {
            return;
        }
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
