package com.exteragram.messenger.updater;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import com.exteragram.messenger.preferences.TgConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLoader;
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

/**
 * GitHub Releases OTA updater for DrawGram.
 */
public final class DrawGramOtaUpdater {
    private static volatile boolean checkedOnStart = false;

    private DrawGramOtaUpdater() {
    }

    public static void autoCheckIfNeeded(Activity activity) {
        if (checkedOnStart || !TgConfig.getAutoCheckOta() || activity == null) {
            return;
        }
        checkedOnStart = true;
        checkForUpdates(activity, null, true);
    }

    public static void checkForUpdates(Activity activity, BaseFragment fragment, boolean silentIfUpToDate) {
        if (activity == null) {
            return;
        }
        String repo = TgConfig.getOtaRepo();
        if (TextUtils.isEmpty(repo) || !repo.contains("/")) {
            return;
        }
        String token = TgConfig.getOtaToken();

        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.github.com/repos/" + repo + "/releases/latest");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "DrawGram-OTA");
                if (!TextUtils.isEmpty(token)) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
                int code = conn.getResponseCode();
                if (code != 200) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() -> {
                            String msg = code == 404
                                    ? "Релизы не найдены (если репо приватный — укажите GitHub токен в настройках DrawGram)"
                                    : "Ошибка проверки OTA: HTTP " + code;
                            showToast(fragment, msg);
                        });
                    }
                    return;
                }

                String jsonText = readStreamAsString(conn.getInputStream());
                JSONObject release = new JSONObject(jsonText);
                String tag = release.optString("tag_name", "");
                String name = release.optString("name", tag);
                String notes = release.optString("body", "");
                JSONArray assets = release.optJSONArray("assets");
                String apkUrl = null;
                String apkName = "DrawGram-update.apk";
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String assetName = asset.optString("name", "");
                        if (assetName.endsWith(".apk")) {
                            apkUrl = asset.optString("browser_download_url", "");
                            apkName = assetName;
                            if (assetName.contains("arm64")) {
                                break;
                            }
                        }
                    }
                }
                if (TextUtils.isEmpty(apkUrl)) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() -> showToast(fragment, "APK в последнем релизе не найден"));
                    }
                    return;
                }

                String lastInstalledTag = TgConfig.INSTANCE.getString("otaLastTag", "");
                if (silentIfUpToDate && !TextUtils.isEmpty(tag) && tag.equals(lastInstalledTag)) {
                    return;
                }

                final String finalApkUrl = apkUrl;
                final String finalApkName = apkName;
                final String finalTag = tag;
                AndroidUtilities.runOnUIThread(() -> showUpdateDialog(activity, fragment, name, finalTag, notes, finalApkUrl, finalApkName));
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

    private static void showUpdateDialog(
            Activity activity,
            BaseFragment fragment,
            String title,
            String tag,
            String notes,
            String apkUrl,
            String apkName
    ) {
        if (activity.isFinishing()) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null);
        builder.setTitle("Доступно OTA-обновление: " + (TextUtils.isEmpty(title) ? tag : title));
        String message = TextUtils.isEmpty(notes) ? "Файл: " + apkName : notes + "\n\nФайл: " + apkName;
        builder.setMessage(message);
        builder.setPositiveButton("Скачать и установить", (d, w) -> downloadAndInstall(activity, fragment, tag, apkUrl, apkName));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        if (fragment != null) {
            fragment.showDialog(builder.create());
        } else {
            builder.show();
        }
    }

    private static void downloadAndInstall(
            Activity activity,
            BaseFragment fragment,
            String tag,
            String apkUrl,
            String apkName
    ) {
        AlertDialog progressDialog = new AlertDialog.Builder(activity, fragment != null ? fragment.getResourceProvider() : null)
                .setMessage("Загрузка " + apkName + "...")
                .create();
        progressDialog.setCancelable(false);
        progressDialog.setCanceledOnTouchOutside(false);
        progressDialog.show();

        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(apkUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                String token = TgConfig.getOtaToken();
                if (!TextUtils.isEmpty(token)) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
                File outDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
                File outFile = new File(outDir, apkName);
                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                    }
                }
                if (!TextUtils.isEmpty(tag)) {
                    TgConfig.INSTANCE.putString("otaLastTag", tag);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    installApkFile(activity, outFile);
                });
            } catch (Throwable e) {
                FileLog.e("DrawGramOtaUpdater download failed", e);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    showToast(fragment, "Ошибка загрузки OTA: " + e.getMessage());
                });
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static void installApkFile(Activity activity, File apkFile) {
        try {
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
        }
    }

    private static String readStreamAsString(InputStream is) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toString("UTF-8");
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
