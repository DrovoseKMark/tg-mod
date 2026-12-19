package com.exteragram.messenger.updater;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import com.exteragram.messenger.preferences.TgConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.utils.proxy.ProxySettings;

import java.lang.ref.WeakReference;

/**
 * Un-obfuscated stable bridge exposed to dynamically loaded DrawGram hot-patch modules.
 */
public final class DrawGramPatchBridge {
    public interface CommandInterceptor {
        boolean onOutgoingCommand(int currentAccount, long dialogId, String text);
    }

    public interface SubscriptionHeadersProvider {
        java.util.Map<String, String> getHeaders();
    }

    private static final DrawGramPatchBridge INSTANCE = new DrawGramPatchBridge();

    private volatile WeakReference<Activity> activityRef = new WeakReference<>(null);
    private volatile CommandInterceptor outgoingCommandInterceptor;
    private volatile SubscriptionHeadersProvider subscriptionHeadersProvider;

    private DrawGramPatchBridge() {
    }

    public static DrawGramPatchBridge getInstance() {
        return INSTANCE;
    }

    public void setCurrentActivity(Activity activity) {
        if (activity != null) {
            activityRef = new WeakReference<>(activity);
        }
    }

    public Activity getCurrentActivity() {
        Activity activity = activityRef.get();
        if (activity != null && (activity.isFinishing() || activity.isDestroyed())) {
            return null;
        }
        return activity;
    }

    public Context getApplicationContext() {
        return ApplicationLoader.applicationContext;
    }

    public String getAppVersionName() {
        return BuildVars.BUILD_VERSION_STRING;
    }

    public int getAppVersionCode() {
        return BuildVars.BUILD_VERSION;
    }

    public String getLoadedHotPatchVersion() {
        return TgConfig.INSTANCE.getString("hotpatch_version", "");
    }

    public void runOnUIThread(Runnable runnable) {
        if (runnable != null) {
            AndroidUtilities.runOnUIThread(runnable);
        }
    }

    public void showBulletin(String message) {
        if (TextUtils.isEmpty(message)) {
            return;
        }
        String lower = message.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("хот-патч") || lower.contains("hotpatch") || lower.contains("hot-patch")) {
            org.telegram.messenger.FileLog.d("DrawGramPatchBridge suppressed bulletin: " + message);
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BulletinFactory.global().createSimpleBulletin(R.raw.info, message).show();
            } catch (Throwable ignored) {
            }
        });
    }

    public String getConfigString(String key, String defaultValue) {
        if (TextUtils.isEmpty(key)) {
            return defaultValue;
        }
        return TgConfig.INSTANCE.getString(key, defaultValue != null ? defaultValue : "");
    }

    public void putConfigString(String key, String value) {
        if (!TextUtils.isEmpty(key)) {
            TgConfig.INSTANCE.putString(key, value != null ? value : "");
        }
    }

    public boolean getConfigBoolean(String key, boolean defaultValue) {
        if (TextUtils.isEmpty(key)) {
            return defaultValue;
        }
        return TgConfig.INSTANCE.getBoolean(key, defaultValue);
    }

    public void putConfigBoolean(String key, boolean value) {
        if (!TextUtils.isEmpty(key)) {
            TgConfig.INSTANCE.putBoolean(key, value);
        }
    }

    public String getSpoofDeviceModel() {
        return TgConfig.getSpoofDeviceModel();
    }

    public void setSpoofDeviceModel(String model) {
        TgConfig.setSpoofDeviceModel(model != null ? model : "");
    }

    public String getCustomHeaderText() {
        return TgConfig.getCustomHeaderText();
    }

    public void setCustomHeaderText(String text) {
        TgConfig.setCustomHeaderText(text != null ? text : "");
    }

    public void setSocksProxy(String host, int port, String user, String password, boolean persist) {
        ProxySettings settings = ProxySettings.builder()
                .setType(ProxySettings.Type.SOCKS5)
                .setAddress(host != null ? host : "")
                .setPort(port)
                .setUser(user != null ? user : "")
                .setPassword(password != null ? password : "")
                .build();
        if (!settings.isValid()) {
            return;
        }
        if (persist) {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean("proxy_enabled", true);
            settings.toSharedPreferences(editor);
            editor.apply();
        }
        AndroidUtilities.runOnUIThread(() -> {
            ConnectionsManager.setProxySettings(true, settings);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
        });
    }

    public void disableProxy(boolean persist) {
        if (persist) {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
            prefs.edit().putBoolean("proxy_enabled", false).apply();
        }
        AndroidUtilities.runOnUIThread(() -> {
            ConnectionsManager.setProxySettings(false, ProxySettings.EMPTY);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
        });
    }

    public void setOutgoingCommandInterceptor(CommandInterceptor interceptor) {
        this.outgoingCommandInterceptor = interceptor;
    }

    public void setSubscriptionHeadersProvider(SubscriptionHeadersProvider provider) {
        this.subscriptionHeadersProvider = provider;
    }

    public java.util.Map<String, String> getSubscriptionHeaders() {
        SubscriptionHeadersProvider provider = this.subscriptionHeadersProvider;
        if (provider == null) {
            return null;
        }
        try {
            return provider.getHeaders();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public boolean dispatchOutgoingCommand(int currentAccount, long dialogId, String text) {
        CommandInterceptor interceptor = this.outgoingCommandInterceptor;
        if (interceptor == null) {
            return false;
        }
        try {
            return interceptor.onOutgoingCommand(currentAccount, dialogId, text);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
