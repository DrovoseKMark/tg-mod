package com.exteragram.messenger.updater;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import com.exteragram.messenger.preferences.TgConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DrawGram OTA updater supporting:
 * 1) Instant no-recompile DEX/JAR hot-patch bundles (DrawGramHotPatchManager)
 * 2) Full APK updates from public/private GitHub Releases or direct JSON manifests
 */
public final class DrawGramOtaUpdater {
    private static final Pattern SHA256_LINE_PATTERN = Pattern.compile("(?i)(?:HOTPATCH_SHA256|SHA256)\\s*[:=]\\s*([a-f0-9]{64})");
    private static final Pattern ENTRY_LINE_PATTERN = Pattern.compile("(?i)HOTPATCH_ENTRY\\s*[:=]\\s*([A-Za-z0-9_.$]+)");
    static final String BUILT_RELEASE_TAG = "v13.2.2-12";

    private static volatile boolean checkedOnStart = false;
    private static volatile File pendingInstallFile = null;

    private DrawGramOtaUpdater() {
    }

    public static void autoCheckIfNeeded(Activity activity) {
        if (activity == null) {
            return;
        }
        DrawGramPatchBridge.getInstance().setCurrentActivity(activity);
        if (checkedOnStart || !TgConfig.getAutoCheckOta()) {
            return;
        }
        checkedOnStart = true;
        checkForUpdates(activity, null, true);
    }

    public static void resumePendingInstall(Activity activity) {
        File file = pendingInstallFile;
        if (activity == null || file == null || !file.exists()) {
            return;
        }
        if (Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls()) {
            pendingInstallFile = null;
            installApkFile(activity, null, file);
        }
    }

    public static void checkForUpdates(Activity activity, BaseFragment fragment, boolean silentIfUpToDate) {
        if (activity == null) {
            return;
        }
        DrawGramPatchBridge.getInstance().setCurrentActivity(activity);
        String source = TgConfig.getOtaRepo().trim();
        if (TextUtils.isEmpty(source)) {
            return;
        }
        boolean isDirectManifest = source.startsWith("http://") || source.startsWith("https://");
        if (!isDirectManifest && !source.contains("/")) {
            return;
        }
        String token = TgConfig.getOtaToken();

        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                String requestUrl = isDirectManifest
                        ? source
                        : "https://api.github.com/repos/" + source + "/releases/latest";
                conn = openGetConnection(requestUrl, token, !isDirectManifest);
                int code = conn.getResponseCode();
                if (code != 200) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() -> {
                            String msg = code == 404
                                    ? "Релизы не найдены (проверьте репозиторий или токен в настройках DrawGram)"
                                    : "Ошибка проверки OTA: HTTP " + code;
                            showToast(fragment, msg);
                        });
                    }
                    return;
                }

                String jsonText = readStreamAsString(conn.getInputStream());
                JSONObject release = new JSONObject(jsonText);

                String tag = nonEmpty(release.optString("tag_name", ""), release.optString("version", ""));
                String name = nonEmpty(release.optString("name", ""), tag);
                String notes = nonEmpty(release.optString("body", ""), release.optString("notes", ""));

                String apkUrl = release.optString("apk_url", "");
                String apkName = release.optString("apk_name", "DrawGram-update.apk");
                String hotpatchUrl = release.optString("hotpatch_url", "");
                String hotpatchVersion = release.optString("hotpatch_version", "");
                String hotpatchSha = release.optString("hotpatch_sha256", "");
                String hotpatchEntry = release.optString("hotpatch_entry", "");
                String apkSha256 = release.optString("apk_sha256", "");
                long apkSize = release.optLong("apk_size", -1L);

                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String assetName = asset.optString("name", "");
                        String downloadUrl = asset.optString("browser_download_url", "");
                        if (TextUtils.isEmpty(downloadUrl)) continue;

                        String lower = assetName.toLowerCase(Locale.US);
                        if ((lower.contains("hotpatch") && (lower.endsWith(".jar") || lower.endsWith(".dex")))
                                && TextUtils.isEmpty(hotpatchUrl)) {
                            hotpatchUrl = downloadUrl;
                            if (TextUtils.isEmpty(hotpatchVersion)) {
                                hotpatchVersion = nonEmpty(tag, assetName);
                            }
                        } else if (lower.endsWith(".apk")) {
                            if (TextUtils.isEmpty(apkUrl) || lower.contains("arm64")) {
                                apkUrl = downloadUrl;
                                apkName = assetName;
                                apkSha256 = parseSha256Digest(asset.optString("digest", ""));
                                apkSize = asset.optLong("size", -1L);
                                if (lower.contains("arm64") && !TextUtils.isEmpty(hotpatchUrl)) {
                                    break;
                                }
                            }
                        }
                    }
                }

                if (TextUtils.isEmpty(hotpatchSha) && !TextUtils.isEmpty(notes)) {
                    Matcher shaM = SHA256_LINE_PATTERN.matcher(notes);
                    if (shaM.find()) {
                        hotpatchSha = shaM.group(1);
                    }
                }
                if (TextUtils.isEmpty(hotpatchEntry) && !TextUtils.isEmpty(notes)) {
                    Matcher entryM = ENTRY_LINE_PATTERN.matcher(notes);
                    if (entryM.find()) {
                        hotpatchEntry = entryM.group(1);
                    }
                }

                String activeHotPatch = DrawGramHotPatchManager.getActiveVersion();
                boolean hasNewHotPatch = !TextUtils.isEmpty(hotpatchUrl)
                        && !TextUtils.isEmpty(hotpatchVersion)
                        && !hotpatchVersion.equals(activeHotPatch);

                if (hasNewHotPatch) {
                    final String finalPatchUrl = hotpatchUrl;
                    final String finalPatchVer = hotpatchVersion;
                    final String finalPatchSha = hotpatchSha;
                    final String finalPatchEntry = hotpatchEntry;
                    AndroidUtilities.runOnUIThread(() -> showHotPatchDialog(
                            activity, fragment, name, finalPatchVer, notes,
                            finalPatchUrl, finalPatchSha, finalPatchEntry
                    ));
                    return;
                }

                if (TextUtils.isEmpty(apkUrl)) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() -> showToast(fragment, "Обновлений пока нет (актуальная сборка " + BuildVars.BUILD_VERSION_STRING + ")"));
                    }
                    return;
                }

                if (isAlreadyInstalledRelease(tag)) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() -> showToast(fragment, "Установлена актуальная версия (" + tag + ")"));
                    }
                    return;
                }

                final String finalApkUrl = apkUrl;
                final String finalApkName = apkName;
                final String finalTag = tag;
                final String finalApkSha256 = apkSha256;
                final long finalApkSize = apkSize;
                AndroidUtilities.runOnUIThread(() -> showApkUpdateDialog(activity, fragment, name, finalTag, notes, finalApkUrl, finalApkName, finalApkSha256, finalApkSize));
            } catch (Throwable e) {
                FileLog.e("DrawGramOtaUpdater check failed", e);
                if (!silentIfUpToDate) {
                    AndroidUtilities.runOnUIThread(() -> showToast(fragment, "Не удалось проверить обновления: " + e.getMessage()));
                }
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static boolean isAlreadyInstalledRelease(String tag) {
        if (TextUtils.isEmpty(tag)) {
            return false;
        }
        if (tag.equals(BUILT_RELEASE_TAG)) {
            return true;
        }
        int remoteRun = parseBuildRunNumber(tag);
        int localRun = parseBuildRunNumber(BUILT_RELEASE_TAG);
        if (remoteRun > 0 && localRun > 0 && remoteRun <= localRun) {
            return true;
        }
        // Do not trust the previously downloaded tag: an earlier build used
        // to remember it before the package installer actually succeeded, so
        // a failed install hid every later OTA offer. Only the tag compiled
        // into the running APK proves the update is installed.
        String buildVer = BuildVars.BUILD_VERSION_STRING;
        return !TextUtils.isEmpty(buildVer) && (tag.equals(buildVer) || tag.equals("v" + buildVer));
    }

    private static int parseBuildRunNumber(String tag) {
        if (TextUtils.isEmpty(tag)) {
            return -1;
        }
        int dash = tag.lastIndexOf('-');
        if (dash < 0 || dash >= tag.length() - 1) {
            return -1;
        }
        try {
            return Integer.parseInt(tag.substring(dash + 1).trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static void showHotPatchDialog(
            Activity activity,
            BaseFragment fragment,
            String title,
            String patchVersion,
            String notes,
            String patchUrl,
            String patchSha,
            String patchEntry
    ) {
        if (activity.isFinishing()) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null);
        builder.setTitle("Быстрое OTA-обновление: " + (TextUtils.isEmpty(title) ? patchVersion : title));
        String body = (TextUtils.isEmpty(notes) ? "Лёгкий модуль без пересборки и переустановки APK." : notes)
                + "\n\nВерсия модуля: " + patchVersion;
        builder.setMessage(body);
        builder.setPositiveButton("Применить сейчас", (d, w) -> downloadAndApplyHotPatch(activity, fragment, patchVersion, patchUrl, patchSha, patchEntry));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showAlert(fragment, builder);
    }

    private static void downloadAndApplyHotPatch(
            Activity activity,
            BaseFragment fragment,
            String patchVersion,
            String patchUrl,
            String patchSha,
            String patchEntry
    ) {
        AlertDialog progressDialog = createProgressDialog(activity, fragment, "Загрузка модуля " + patchVersion + "...");
        progressDialog.show();

        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openGetConnection(patchUrl, TgConfig.getOtaToken(), false);
                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new IllegalStateException("HTTP " + code);
                }
                byte[] patchBytes = readStreamAsBytes(conn.getInputStream());
                boolean ok = DrawGramHotPatchManager.installAndLoad(activity, patchBytes, patchVersion, patchSha, patchEntry);
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuietly(progressDialog);
                    showToast(fragment, ok
                            ? "OTA-модуль " + patchVersion + " применён без перезапуска"
                            : "Ошибка применения OTA-модуля (проверьте SHA-256 / формат)");
                });
            } catch (Throwable e) {
                FileLog.e("DrawGramHotPatch download failed", e);
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuietly(progressDialog);
                    showToast(fragment, "Ошибка загрузки модуля: " + e.getMessage());
                });
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static void showApkUpdateDialog(
            Activity activity,
            BaseFragment fragment,
            String title,
            String tag,
            String notes,
            String apkUrl,
            String apkName,
            String apkSha256,
            long apkSize
    ) {
        if (activity.isFinishing()) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null);
        builder.setTitle("Доступно OTA-обновление: " + (TextUtils.isEmpty(title) ? tag : title));
        String sizeText = apkSize > 0
                ? String.format(Locale.US, " (%.1f МБ)", apkSize / (1024.0 * 1024.0))
                : "";
        String message = TextUtils.isEmpty(notes) ? "Файл: " + apkName + sizeText : notes + "\n\nФайл: " + apkName + sizeText;
        builder.setMessage(message);
        builder.setPositiveButton("Скачать и установить", (d, w) -> downloadAndInstallApk(activity, fragment, tag, apkUrl, apkName, apkSha256, apkSize));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showAlert(fragment, builder);
    }

    private static void downloadAndInstallApk(
            Activity activity,
            BaseFragment fragment,
            String tag,
            String apkUrl,
            String apkName,
            String expectedSha256,
            long expectedSize
    ) {
        AlertDialog progressDialog = createProgressDialog(activity, fragment, "Подключение к серверу OTA...");
        progressDialog.show();

        Utilities.globalQueue.postRunnable(() -> {
            File outDir = new File(activity.getCacheDir(), "ota_updates");
            if (!outDir.exists()) {
                outDir.mkdirs();
            } else {
                File[] oldFiles = outDir.listFiles();
                if (oldFiles != null) {
                    for (File old : oldFiles) {
                        if (old != null && old.isFile()) {
                            old.delete();
                        }
                    }
                }
            }
            File outFile = new File(outDir, apkName);
            File partFile = new File(outDir, apkName + ".part");
            String normalizedSha = normalizeSha256(expectedSha256);
            Throwable lastError = null;

            // Two attempts: a download through the embedded proxy or a flaky
            // mobile network can be cut short; never hand an unverified file
            // to the package installer (it showed "package is corrupted").
            for (int attempt = 1; attempt <= 2; attempt++) {
                HttpURLConnection conn = null;
                try {
                    if (partFile.exists()) {
                        partFile.delete();
                    }
                    conn = openGetConnection(apkUrl, TgConfig.getOtaToken(), false);
                    int code = conn.getResponseCode();
                    if (code != 200) {
                        throw new IllegalStateException("HTTP " + code);
                    }
                    long totalBytes = parseContentLength(conn);
                    if (totalBytes <= 0 && expectedSize > 0) {
                        totalBytes = expectedSize;
                    }
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    long downloaded = 0L;
                    long lastUiUpdate = 0L;
                    try (InputStream in = new BufferedInputStream(conn.getInputStream());
                         FileOutputStream out = new FileOutputStream(partFile)) {
                        byte[] buf = new byte[32768];
                        int read;
                        while ((read = in.read(buf)) != -1) {
                            out.write(buf, 0, read);
                            digest.update(buf, 0, read);
                            downloaded += read;
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate >= 200) {
                                lastUiUpdate = now;
                                final String progressMsg = formatProgress(apkName, downloaded, totalBytes);
                                AndroidUtilities.runOnUIThread(() -> {
                                    try {
                                        progressDialog.setMessage(progressMsg);
                                    } catch (Throwable ignored) {
                                    }
                                });
                            }
                        }
                        out.flush();
                    }

                    String actualSha = toHex(digest.digest());
                    boolean sizeMismatch = downloaded <= 0L
                            || (totalBytes > 0 && downloaded != totalBytes)
                            || (expectedSize > 0 && downloaded != expectedSize);
                    boolean shaMismatch = normalizedSha.length() > 0 && !normalizedSha.equals(actualSha);
                    if (sizeMismatch || shaMismatch) {
                        throw new IllegalStateException(sizeMismatch
                                ? "файл скачан не полностью (" + downloaded + " из " + totalBytes + " байт)"
                                : "контрольная сумма SHA-256 не совпала");
                    }
                    if (outFile.exists()) {
                        outFile.delete();
                    }
                    if (!partFile.renameTo(outFile)) {
                        throw new IllegalStateException("не удалось сохранить файл обновления");
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        dismissQuietly(progressDialog);
                        installApkFile(activity, fragment, outFile);
                    });
                    return;
                } catch (Throwable e) {
                    lastError = e;
                    FileLog.e("DrawGramOtaUpdater download attempt " + attempt + " failed", e);
                    if (partFile.exists()) {
                        partFile.delete();
                    }
                    if (outFile.exists()) {
                        outFile.delete();
                    }
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
            final Throwable error = lastError;
            AndroidUtilities.runOnUIThread(() -> {
                dismissQuietly(progressDialog);
                showToast(fragment, "Ошибка загрузки OTA: " + (error != null ? error.getMessage() : "неизвестная ошибка"));
            });
        });
    }

    private static void installApkFile(Activity activity, BaseFragment fragment, File apkFile) {
        if (activity == null || apkFile == null || !apkFile.exists()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
                pendingInstallFile = apkFile;
                AlertDialog.Builder permBuilder = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null);
                permBuilder.setTitle("Разрешите установку");
                permBuilder.setMessage("Чтобы DrawGram смог установить скачанное OTA-обновление, разрешите установку из этого источника в настройках Android.");
                permBuilder.setPositiveButton("Открыть настройки", (d, w) -> {
                    try {
                        Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(permIntent);
                    } catch (Throwable e) {
                        FileLog.e("Failed to open unknown app sources settings", e);
                    }
                });
                permBuilder.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> pendingInstallFile = null);
                showAlert(fragment, permBuilder);
                return;
            }

            Uri uri;
            if (Build.VERSION.SDK_INT >= 24) {
                uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", apkFile);
            } else {
                uri = Uri.fromFile(apkFile);
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (Throwable e) {
            FileLog.e("Failed to launch APK installer", e);
            showToast(fragment, "Не удалось открыть установщик: " + e.getMessage());
        }
    }

    private static HttpURLConnection openGetConnection(String targetUrl, String token, boolean isGitHubApi) throws Exception {
        String currentUrl = targetUrl;
        java.net.Proxy activeProxy = com.exteragram.messenger.vpn.DrawGramVpnManager.getActiveJavaProxy();
        for (int redirects = 0; redirects < 6; redirects++) {
            URL url = new URL(currentUrl);
            HttpURLConnection conn = (HttpURLConnection) (activeProxy != java.net.Proxy.NO_PROXY
                    ? url.openConnection(activeProxy)
                    : url.openConnection());
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "DrawGram-OTA");
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (isGitHubApi) {
                conn.setRequestProperty("Accept", "application/vnd.github+json");
            }
            if (!TextUtils.isEmpty(token) && url.getHost() != null && url.getHost().endsWith("github.com")) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String next = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(next)) {
                    throw new IllegalStateException("Empty redirect Location");
                }
                currentUrl = new URL(url, next).toString();
                isGitHubApi = false;
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects");
    }

    private static long parseContentLength(HttpURLConnection conn) {
        String header = conn.getHeaderField("Content-Length");
        if (!TextUtils.isEmpty(header)) {
            try {
                return Long.parseLong(header.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return -1L;
    }

    private static AlertDialog createProgressDialog(Activity activity, BaseFragment fragment, String initialMessage) {
        AlertDialog dialog = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null)
                .setMessage(initialMessage)
                .create();
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        return dialog;
    }

    private static void showAlert(BaseFragment fragment, AlertDialog.Builder builder) {
        if (fragment != null) {
            fragment.showDialog(builder.create());
        } else {
            builder.show();
        }
    }

    private static void dismissQuietly(AlertDialog dialog) {
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String formatProgress(String apkName, long downloaded, long total) {
        double mbDown = downloaded / (1024.0 * 1024.0);
        if (total > 0) {
            int pct = (int) Math.min(100, (downloaded * 100L) / total);
            double mbTotal = total / (1024.0 * 1024.0);
            return String.format(Locale.US, "Загрузка %s\n%d%% (%.1f / %.1f МБ)", apkName, pct, mbDown, mbTotal);
        }
        return String.format(Locale.US, "Загрузка %s\n%.1f МБ", apkName, mbDown);
    }

    private static String nonEmpty(String primary, String fallback) {
        return !TextUtils.isEmpty(primary) ? primary : (fallback != null ? fallback : "");
    }

    private static String parseSha256Digest(String digest) {
        if (TextUtils.isEmpty(digest)) {
            return "";
        }
        String value = digest.trim();
        if (value.regionMatches(true, 0, "sha256:", 0, 7)) {
            value = value.substring(7);
        }
        return normalizeSha256(value);
    }

    private static String normalizeSha256(String value) {
        if (TextUtils.isEmpty(value)) {
            return "";
        }
        String trimmed = value.trim().toLowerCase(Locale.US);
        if (trimmed.regionMatches(true, 0, "sha256:", 0, 7)) {
            trimmed = trimmed.substring(7);
        }
        if (trimmed.length() != 64) {
            return "";
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return "";
            }
        }
        return trimmed;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static byte[] readStreamAsBytes(InputStream is) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private static String readStreamAsString(InputStream is) throws Exception {
        return new String(readStreamAsBytes(is), "UTF-8");
    }

    private static void showToast(BaseFragment fragment, String msg) {
        try {
            if (fragment != null) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, msg).show();
            } else {
                BulletinFactory.global().createSimpleBulletin(R.raw.info, msg).show();
            }
        } catch (Throwable ignored) {
        }
    }
}
