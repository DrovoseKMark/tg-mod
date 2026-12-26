package com.exteragram.messenger.preferences

import android.app.TimePickerDialog
import android.app.Activity
import android.content.Intent
import android.view.View
import com.exteragram.messenger.backup.AyuSettingsTransfer
import android.widget.FrameLayout
import com.exteragram.messenger.cameraStabilization
import com.exteragram.messenger.extendedFramesPerSecond
import com.exteragram.messenger.preferOriginalQuality
import com.exteragram.messenger.updater.DrawGramOtaUpdater
import com.exteragram.messenger.vpn.DrawGramVpnDialogs
import com.exteragram.messenger.vpn.DrawGramVpnManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BuildVars
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationsService
import org.telegram.messenger.R
import org.telegram.tgnet.ConnectionsManager
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LaunchActivity
import java.util.ArrayList

class TgPreferencesActivity : BasePreferencesActivity() {
    private enum class TgItem {
        HEADER_CORE,
        UNLIMITED_FORWARD,
        SKIP_CALL_CONFIRM,
        SHOW_BADGE,
        SHADOW_CORE,

        HEADER_UI,
        HIDE_STATUS_BAR,
        CUSTOM_HEADER_TEXT,
        HIDE_ARCHIVE,
        CAMERA_FLIP_MODE,
        HIDE_TOP_MENU,
        SHOW_BOTTOM_SEARCH,
        SHADOW_UI,

        HEADER_MEDIA,
        MAX_ROUND_QUALITY,
        UNLIMITED_ROUND_DURATION,
        SEAMLESS_CAMERA_SWITCH,
        OPTIMIZE_VIDEO_QUALITY,
        ROUND_60FPS,
        CAMERA_STABILIZATION,
        PREFER_ORIGINAL_STREAM,
        SHADOW_MEDIA,

        HEADER_VPN,
        VPN_ENABLE,
        VPN_SUB_URL,
        VPN_FREE_CHANNEL,
        VPN_SERVER,
        VPN_USER_AGENT,
        VPN_REFRESH,
        VPN_ROUTE_CALLS,
        VPN_FORCE_TCP_CALLS,
        VPN_AUTO_ONLY_BLOCKED,
        VPN_ONLY_KEEP_ALIVE,
        VPN_NOTIFICATION_MODE,
        QUIET_HOURS_ENABLE,
        QUIET_HOURS_START,
        QUIET_HOURS_END,
        SHADOW_VPN,

        HEADER_DEVICE_OTA,
        SPOOF_DEVICE_MODEL,
        HEADER_LOCAL_WALLET,
        LOCAL_STARS_BALANCE,
        LOCAL_GRAM_BALANCE,
        LOCAL_TON_WALLET,
        LOCAL_NFT_BG,
        HEADER_PLUGIN_AI,
        PLUGIN_AI_PRESET,
        PLUGIN_AI_BASE_URL,
        PLUGIN_AI_API_KEY,
        PLUGIN_AI_MODEL,
        OTA_CHECK_NOW,
        OTA_AUTO_CHECK,
        OTA_REPO,
        OTA_TOKEN,
        EXPORT_SETTINGS,
        IMPORT_SETTINGS,
        CLEAR_CACHE_FAST,
        SHADOW_INFO
    }

    override fun getTitle(): String = LocaleController.getString(R.string.TgPreferencesTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.TgPreferencesHeader)))
        items.add(
            uCheck(
                TgItem.UNLIMITED_FORWARD,
                LocaleController.getString(R.string.TgUnlimitedForward),
                TgConfig.unlimitedForward,
                LocaleController.getString(R.string.TgUnlimitedForwardInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.SKIP_CALL_CONFIRM,
                LocaleController.getString(R.string.TgSkipCallConfirmation),
                TgConfig.skipCallConfirmation,
                LocaleController.getString(R.string.TgSkipCallConfirmationInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.SHOW_BADGE,
                LocaleController.getString(R.string.TgPreferencesShowBadge),
                TgConfig.showTgBadge,
                LocaleController.getString(R.string.TgPreferencesShowBadgeInfo)
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.DrawUiHeader)))
        items.add(
            uCheck(
                TgItem.HIDE_STATUS_BAR,
                LocaleController.getString(R.string.DrawHideStatusBar),
                TgConfig.hideStatusBar,
                LocaleController.getString(R.string.DrawHideStatusBarInfo)
            )
        )
        items.add(
            uButton(
                TgItem.CUSTOM_HEADER_TEXT,
                LocaleController.getString(R.string.DrawCustomHeaderText),
                R.drawable.msg_edit,
                TgConfig.customHeaderText.ifEmpty { LocaleController.getString(R.string.tgModAppName) }
            )
        )
        items.add(
            uCheck(
                TgItem.HIDE_ARCHIVE,
                LocaleController.getString(R.string.DrawHideArchive),
                TgConfig.hideArchive,
                LocaleController.getString(R.string.DrawHideArchiveInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.HIDE_TOP_MENU,
                "Скрыть меню (⋮) в шапке чатов",
                TgConfig.hideTopMenuButton,
                "Убирает лишнюю иконку троеточия в правом верхнем углу"
            )
        )
        items.add(
            uCheck(
                TgItem.SHOW_BOTTOM_SEARCH,
                "Нижняя кнопка поиска (лупа)",
                TgConfig.showBottomSearchButton,
                "Отдельная стеклянная кнопка поиска рядом с вкладками"
            )
        )

        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.TgMediaHeader)))
        items.add(
            uCheck(
                TgItem.OPTIMIZE_VIDEO_QUALITY,
                LocaleController.getString(R.string.TgOptimizeVideoQuality),
                TgConfig.optimizeVideoQuality,
                LocaleController.getString(R.string.TgOptimizeVideoQualityInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.ROUND_60FPS,
                LocaleController.getString(R.string.TgRound60Fps),
                extendedFramesPerSecond
            )
        )
        items.add(
            uCheck(
                TgItem.CAMERA_STABILIZATION,
                LocaleController.getString(R.string.TgCameraStabilization),
                cameraStabilization
            )
        )
        items.add(
            uCheck(
                TgItem.PREFER_ORIGINAL_STREAM,
                LocaleController.getString(R.string.TgPreferOriginalStream),
                preferOriginalQuality
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.DrawVpnHeader)))
        items.add(
            uCheck(
                TgItem.VPN_ENABLE,
                LocaleController.getString(R.string.DrawVpnEnable),
                TgConfig.vpnEnabled,
                DrawGramVpnManager.getStatusSummary() + "\n" + LocaleController.getString(R.string.DrawVpnEnableInfo)
            )
        )
        items.add(
            uButton(
                TgItem.VPN_SUB_URL,
                LocaleController.getString(R.string.DrawVpnSubUrl),
                R.drawable.msg_link2,
                if (TgConfig.vpnSubUrl.isEmpty()) "Не задана (используется канал)" else "Настроена (${DrawGramVpnManager.getCachedNodes().size})"
            )
        )
        items.add(
            uButton(
                TgItem.VPN_FREE_CHANNEL,
                "Бесплатный канал (WEB / VLESS)",
                R.drawable.msg_channel,
                TgConfig.vpnFreeChannel.ifEmpty { "Не задан" },
                subtext = "Подтягивает WEB/VLESS-серверы без подписки и меняет заблокированные в фоне"
            )
        )
        val nodes = DrawGramVpnManager.getCachedNodes()
        val selectedServerLabel = when {
            nodes.isEmpty() -> "—"
            TgConfig.vpnSelectedIndex in nodes.indices -> nodes[TgConfig.vpnSelectedIndex].name
            else -> LocaleController.getString(R.string.DrawVpnServerAuto)
        }
        items.add(
            uButton(
                TgItem.VPN_SERVER,
                LocaleController.getString(R.string.DrawVpnServer),
                R.drawable.msg_list,
                selectedServerLabel
            )
        )
        items.add(
            uButton(
                TgItem.VPN_USER_AGENT,
                "Клиент подписки (User-Agent)",
                R.drawable.msg_bot,
                TgConfig.getSelectedVpnUserAgentLabel()
            )
        )
        items.add(
            uButton(
                TgItem.VPN_REFRESH,
                LocaleController.getString(R.string.DrawVpnRefresh),
                R.drawable.msg_retry,
                if (DrawGramVpnManager.lastLatencyMs > 0) "${DrawGramVpnManager.lastLatencyMs} мс" else ""
            )
        )
        items.add(
            uCheck(
                TgItem.VPN_ROUTE_CALLS,
                LocaleController.getString(R.string.DrawVpnRouteCalls),
                TgConfig.vpnRouteCalls
            )
        )
        items.add(
            uCheck(
                TgItem.VPN_FORCE_TCP_CALLS,
                LocaleController.getString(R.string.DrawVpnForceTcpCalls),
                TgConfig.vpnForceTcpCalls
            )
        )
        items.add(
            uCheck(
                TgItem.VPN_AUTO_ONLY_BLOCKED,
                "Авто-VPN только при блокировке",
                TgConfig.vpnAutoOnlyWhenBlocked,
                "Включает прокси только если прямое соединение с Telegram недоступно"
            )
        )
        items.add(
            uCheck(
                TgItem.VPN_ONLY_KEEP_ALIVE,
                "В фоне держать только VPN",
                TgConfig.vpnOnlyKeepAlive,
                "Если VPN выключен, фоновый keep-alive сервис не удерживается"
            )
        )
        items.add(
            uButton(
                TgItem.VPN_NOTIFICATION_MODE,
                "Уведомление VPN в шторке",
                R.drawable.msg_list,
                getVpnNotificationModeLabel()
            )
        )
        items.add(
            uCheck(
                TgItem.QUIET_HOURS_ENABLE,
                "Тихие часы (режим экономии)",
                TgConfig.quietHoursEnabled,
                "В заданное время автоматически отключает VPN и фоновый сервис"
            )
        )
        items.add(
            uButton(
                TgItem.QUIET_HOURS_START,
                "Начало тихих часов",
                R.drawable.msg_edit,
                TgConfig.formatMinutesHHmm(TgConfig.quietHoursStartMinutes)
            )
        )
        items.add(
            uButton(
                TgItem.QUIET_HOURS_END,
                "Конец тихих часов",
                R.drawable.msg_edit,
                TgConfig.formatMinutesHHmm(TgConfig.quietHoursEndMinutes)
            )
        )
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader("Локальные балансы и NFT (только UI)"))
        items.add(
            uButton(
                TgItem.LOCAL_STARS_BALANCE,
                "Локальный баланс Stars",
                R.drawable.msg_edit,
                if (TgConfig.localStarsBalance < 0L) "Реальный" else TgConfig.localStarsBalance.toString(),
                subtext = "Меняет отображение только на этом устройстве (-1 = реальный)"
            )
        )
        items.add(
            uButton(
                TgItem.LOCAL_GRAM_BALANCE,
                "Локальный баланс Gram / TON",
                R.drawable.msg_edit,
                TgConfig.localGramBalance.ifEmpty { "Реальный" },
                subtext = "Визуальное отображение баланса (пусто = реальный)"
            )
        )
        items.add(
            uCheck(
                TgItem.LOCAL_TON_WALLET,
                "Локальная активация TON-кошелька",
                TgConfig.localTonWalletEnabled
            )
        )
        items.add(
            uCheck(
                TgItem.LOCAL_NFT_BG,
                "Локальный NFT-фон сообщений",
                TgConfig.localNftBgEnabled
            )
        )
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader("ИИ-проверка и пересоздание плагинов"))
        items.add(
            uButton(
                TgItem.PLUGIN_AI_PRESET,
                "Провайдер ИИ",
                R.drawable.msg_bot,
                TgConfig.pluginAiPreset,
                subtext = "OpenAI, OpenRouter, Gemini, DeepSeek, Groq, Ollama или свой"
            )
        )
        items.add(
            uButton(
                TgItem.PLUGIN_AI_BASE_URL,
                "API Base URL",
                R.drawable.msg_link2,
                TgConfig.pluginAiBaseUrl.ifEmpty { "Не задан" }
            )
        )
        items.add(
            uButton(
                TgItem.PLUGIN_AI_API_KEY,
                "API Key",
                R.drawable.msg_secret,
                if (TgConfig.pluginAiApiKey.isEmpty()) "Не задан" else "••••••••"
            )
        )
        items.add(
            uButton(
                TgItem.PLUGIN_AI_MODEL,
                "Модель ИИ",
                R.drawable.msg_edit,
                TgConfig.pluginAiModel.ifEmpty { "Не задана" }
            )
        )
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(LocaleController.getString(R.string.DrawSpoofDeviceHeader)))
        items.add(
            uButton(
                TgItem.SPOOF_DEVICE_MODEL,
                LocaleController.getString(R.string.DrawSpoofDeviceModel),
                R.drawable.msg2_devices,
                TgConfig.spoofDeviceModel.ifEmpty { "Default" }
            )
        )
        items.add(
            uButton(
                TgItem.OTA_CHECK_NOW,
                LocaleController.getString(R.string.DrawOtaCheckNow),
                R.drawable.msg_download,
                BuildVars.BUILD_VERSION_STRING
            )
        )
        items.add(
            uCheck(
                TgItem.OTA_AUTO_CHECK,
                LocaleController.getString(R.string.DrawOtaAutoCheck),
                TgConfig.autoCheckOta
            )
        )
        items.add(
            uButton(
                TgItem.OTA_REPO,
                LocaleController.getString(R.string.DrawOtaRepo),
                R.drawable.msg_link2,
                TgConfig.otaRepo
            )
        )
        items.add(
            uButton(
                TgItem.OTA_TOKEN,
                LocaleController.getString(R.string.DrawOtaToken),
                R.drawable.msg_secret,
                if (TgConfig.otaToken.isEmpty()) "—" else "••••••"
            )
        )
        items.add(
            uButton(
                TgItem.EXPORT_SETTINGS,
                "Экспорт настроек (AyuGram + DrawGram)",
                R.drawable.msg_download,
                subtext = "Сохранить файл .json для переноса без сессий и токенов"
            )
        )
        items.add(
            uButton(
                TgItem.IMPORT_SETTINGS,
                "Импорт настроек (.json / .extera)",
                R.drawable.msg_list,
                subtext = "Перенос настроек из файла экспорта AyuGram, exteraGram или DrawGram"
            )
        )
        items.add(
            uButton(
                TgItem.CLEAR_CACHE_FAST,
                "Очистить кэш в один тап",
                R.drawable.msg_delete,
                subtext = "Удаляет временные файлы и кэш без выхода из аккаунта"
            )
        )
        items.add(
            UItem.asShadow(
                LocaleController.getString(R.string.TgPreferencesPlaceholderInfo) +
                    "\n\n" +
                    LocaleController.formatString(R.string.TgPreferencesVersionInfo, BuildVars.BUILD_VERSION_STRING)
            )
        )
    }

    private fun getCameraFlipModeLabel(): String = when (TgConfig.cameraFlipGestureMode) {
        1 -> LocaleController.getString(R.string.DrawCameraFlipSwipeOnly)
        2 -> LocaleController.getString(R.string.DrawCameraFlipTapOnly)
        3 -> LocaleController.getString(R.string.DrawCameraFlipButtonOnly)
        else -> LocaleController.getString(R.string.DrawCameraFlipTapAndSwipe)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val clicked = TgItem.entries.getOrNull(item.id - 1) ?: return
        when (clicked) {
            TgItem.UNLIMITED_FORWARD -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.unlimitedForward = !TgConfig.unlimitedForward
            }
            TgItem.SKIP_CALL_CONFIRM -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.skipCallConfirmation = !TgConfig.skipCallConfirmation
            }
            TgItem.SHOW_BADGE -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.showTgBadge = !TgConfig.showTgBadge
            }
            TgItem.HIDE_STATUS_BAR -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideStatusBar = !TgConfig.hideStatusBar
                (parentActivity as? LaunchActivity)?.applyDrawGramStatusBarVisibility()
            }
            TgItem.CUSTOM_HEADER_TEXT -> showInputDialog(
                title = LocaleController.getString(R.string.DrawCustomHeaderText),
                subtitle = LocaleController.getString(R.string.DrawCustomHeaderTextInfo),
                currentValue = TgConfig.customHeaderText
            ) { value ->
                TgConfig.customHeaderText = value
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                listView?.adapter?.update(true)
            }
            TgItem.HIDE_ARCHIVE -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideArchive = !TgConfig.hideArchive
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogsNeedReload)
            }
            TgItem.CAMERA_FLIP_MODE -> showCameraFlipDialog()
            TgItem.HIDE_TOP_MENU -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideTopMenuButton = !TgConfig.hideTopMenuButton
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            TgItem.SHOW_BOTTOM_SEARCH -> toggleBooleanSettingAndRefresh(item) {
                val next = !TgConfig.showBottomSearchButton
                TgConfig.bottomSearchPosition = if (next) 0 else 2
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            TgItem.MAX_ROUND_QUALITY -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.maxRoundVideoQuality = !TgConfig.maxRoundVideoQuality
            }
            TgItem.UNLIMITED_ROUND_DURATION -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.unlimitedRoundVideoDuration = !TgConfig.unlimitedRoundVideoDuration
            }
            TgItem.SEAMLESS_CAMERA_SWITCH -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.seamlessCameraSwitch = !TgConfig.seamlessCameraSwitch
            }
            TgItem.OPTIMIZE_VIDEO_QUALITY -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.optimizeVideoQuality = !TgConfig.optimizeVideoQuality
            }
            TgItem.ROUND_60FPS -> toggleBooleanSettingAndRefresh(item) {
                extendedFramesPerSecond = !extendedFramesPerSecond
            }
            TgItem.CAMERA_STABILIZATION -> toggleBooleanSettingAndRefresh(item) {
                cameraStabilization = !cameraStabilization
            }
            TgItem.PREFER_ORIGINAL_STREAM -> toggleBooleanSettingAndRefresh(item) {
                preferOriginalQuality = !preferOriginalQuality
            }
            TgItem.VPN_ENABLE -> {
                val next = !TgConfig.vpnEnabled
                if (next && TgConfig.vpnSubUrl.isEmpty() && DrawGramVpnManager.getCachedNodes().isEmpty()) {
                    if (TgConfig.vpnFreeChannel.isNotEmpty()) {
                        TgConfig.vpnEnabled = true
                        listView?.adapter?.update(true)
                        DrawGramVpnManager.refreshSubscriptionAndPingAsync(
                            TgConfig.vpnFreeChannel,
                            enableVpn = true,
                            saveAsSubUrl = false
                        ) { _, _, msg ->
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show()
                            listView?.adapter?.update(true)
                        }
                    } else {
                        DrawGramVpnDialogs.showSubInputDialog(this) {
                            listView?.adapter?.update(true)
                        }
                    }
                } else {
                    TgConfig.vpnEnabled = next
                    listView?.adapter?.update(true)
                    if (next) {
                        DrawGramVpnManager.startOrRestartAsync(false) { _, msg ->
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show()
                            listView?.adapter?.update(true)
                        }
                    } else {
                        DrawGramVpnManager.stopAsync {
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "VLESS VPN выключен").show()
                            listView?.adapter?.update(true)
                        }
                    }
                }
            }
            TgItem.VPN_FREE_CHANNEL -> showInputDialog(
                title = "Бесплатный канал (WEB / VLESS)",
                subtitle = "Ссылка на публичный канал, например https://t.me/s/vless_free_configs",
                currentValue = TgConfig.vpnFreeChannel
            ) { value ->
                val normalized = if (value.startsWith("@")) {
                    "https://t.me/s/" + value.removePrefix("@")
                } else if (value.startsWith("https://t.me/") && !value.startsWith("https://t.me/s/")) {
                    value.replaceFirst("https://t.me/", "https://t.me/s/")
                } else {
                    value
                }
                TgConfig.vpnFreeChannel = normalized
                listView?.adapter?.update(true)
                if (normalized.isNotEmpty()) {
                    DrawGramVpnManager.refreshSubscriptionAndPingAsync(
                        normalized,
                        enableVpn = true,
                        saveAsSubUrl = false
                    ) { _, _, msg ->
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show()
                        listView?.adapter?.update(true)
                    }
                }
            }
            TgItem.VPN_SUB_URL -> DrawGramVpnDialogs.showSubInputDialog(this) {
                listView?.adapter?.update(true)
            }
            TgItem.VPN_SERVER -> DrawGramVpnDialogs.showServerPickerDialog(this) {
                listView?.adapter?.update(true)
            }
            TgItem.VPN_USER_AGENT -> DrawGramVpnDialogs.showUserAgentPickerDialog(this) {
                listView?.adapter?.update(true)
            }
            TgItem.VPN_REFRESH -> {
                if (TgConfig.vpnSubUrl.isEmpty() && DrawGramVpnManager.getCachedNodes().isEmpty()) {
                    if (TgConfig.vpnFreeChannel.isNotEmpty()) {
                        DrawGramVpnManager.refreshSubscriptionAndPingAsync(
                            TgConfig.vpnFreeChannel,
                            enableVpn = TgConfig.vpnEnabled,
                            saveAsSubUrl = false
                        ) { _, _, msg ->
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show()
                            listView?.adapter?.update(true)
                        }
                    } else {
                        DrawGramVpnDialogs.showSubInputDialog(this) {
                            listView?.adapter?.update(true)
                        }
                    }
                } else {
                    val src = TgConfig.vpnSubUrl.ifEmpty { TgConfig.vpnFreeChannel }
                    DrawGramVpnDialogs.refreshWithProgress(this, src, TgConfig.vpnEnabled) {
                        listView?.adapter?.update(true)
                    }
                }
            }
            TgItem.VPN_ROUTE_CALLS -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.vpnRouteCalls = !TgConfig.vpnRouteCalls
            }
            TgItem.VPN_FORCE_TCP_CALLS -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.vpnForceTcpCalls = !TgConfig.vpnForceTcpCalls
            }
            TgItem.VPN_AUTO_ONLY_BLOCKED -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.vpnAutoOnlyWhenBlocked = !TgConfig.vpnAutoOnlyWhenBlocked
            }
            TgItem.VPN_ONLY_KEEP_ALIVE -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.vpnOnlyKeepAlive = !TgConfig.vpnOnlyKeepAlive
                parentActivity?.let { NotificationsService.reconcileServiceState(it) }
            }
            TgItem.VPN_NOTIFICATION_MODE -> showVpnNotificationModeDialog()
            TgItem.QUIET_HOURS_ENABLE -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.quietHoursEnabled = !TgConfig.quietHoursEnabled
                parentActivity?.let { NotificationsService.reconcileServiceState(it) }
            }
            TgItem.QUIET_HOURS_START -> showQuietTimePicker(isStart = true)
            TgItem.QUIET_HOURS_END -> showQuietTimePicker(isStart = false)
            TgItem.SPOOF_DEVICE_MODEL -> showInputDialog(
                title = LocaleController.getString(R.string.DrawSpoofDeviceModel),
                subtitle = LocaleController.getString(R.string.DrawSpoofDeviceModelInfo),
                currentValue = TgConfig.spoofDeviceModel
            ) { value ->
                TgConfig.spoofDeviceModel = value
                ConnectionsManager.setSpoofDeviceModelAll(value)
                BulletinFactory.of(this).createSimpleBulletin(
                    R.raw.info,
                    "Модель применена к соединению (${value.ifEmpty { "по умолчанию" }})."
                ).show()
                listView?.adapter?.update(true)
            }
            TgItem.LOCAL_STARS_BALANCE -> showInputDialog(
                title = "Локальный баланс Stars",
                subtitle = "Введите число (или -1 чтобы вернуть реальный баланс)",
                currentValue = if (TgConfig.localStarsBalance < 0L) "" else TgConfig.localStarsBalance.toString()
            ) { value ->
                TgConfig.localStarsBalance = value.toLongOrNull() ?: -1L
                listView?.adapter?.update(true)
            }
            TgItem.LOCAL_GRAM_BALANCE -> showInputDialog(
                title = "Локальный баланс Gram / TON",
                subtitle = "Введите число (или оставьте пустым для реального баланса)",
                currentValue = TgConfig.localGramBalance
            ) { value ->
                TgConfig.localGramBalance = value
                listView?.adapter?.update(true)
            }
            TgItem.LOCAL_TON_WALLET -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.localTonWalletEnabled = !TgConfig.localTonWalletEnabled
            }
            TgItem.LOCAL_NFT_BG -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.localNftBgEnabled = !TgConfig.localNftBgEnabled
            }
            TgItem.PLUGIN_AI_PRESET -> {
                val names = com.exteragram.messenger.ai.PluginAiGuard.PRESETS.map { it.name }.toTypedArray()
                AlertDialog.Builder(parentActivity ?: return)
                    .setTitle("Провайдер ИИ")
                    .setItems(names) { _, which ->
                        val preset = com.exteragram.messenger.ai.PluginAiGuard.PRESETS[which]
                        TgConfig.pluginAiPreset = preset.name
                        if (preset.baseUrl.isNotEmpty()) TgConfig.pluginAiBaseUrl = preset.baseUrl
                        if (preset.defaultModel.isNotEmpty()) TgConfig.pluginAiModel = preset.defaultModel
                        listView?.adapter?.update(true)
                    }
                    .show()
            }
            TgItem.PLUGIN_AI_BASE_URL -> showInputDialog(
                title = "API Base URL",
                subtitle = "OpenAI-совместимый URL (например https://openrouter.ai/api/v1)",
                currentValue = TgConfig.pluginAiBaseUrl
            ) { value ->
                TgConfig.pluginAiBaseUrl = value
                listView?.adapter?.update(true)
            }
            TgItem.PLUGIN_AI_API_KEY -> showInputDialog(
                title = "API Key",
                subtitle = "Ключ провайдера (для локальной Ollama можно оставить пустым)",
                currentValue = TgConfig.pluginAiApiKey
            ) { value ->
                TgConfig.pluginAiApiKey = value
                listView?.adapter?.update(true)
            }
            TgItem.PLUGIN_AI_MODEL -> showInputDialog(
                title = "Модель ИИ",
                subtitle = "Например gpt-4o-mini, gemini-2.5-flash, deepseek-chat",
                currentValue = TgConfig.pluginAiModel
            ) { value ->
                TgConfig.pluginAiModel = value
                listView?.adapter?.update(true)
            }
            TgItem.OTA_CHECK_NOW -> {
                parentActivity?.let { DrawGramOtaUpdater.checkForUpdates(it, this, false) }
            }
            TgItem.OTA_AUTO_CHECK -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.autoCheckOta = !TgConfig.autoCheckOta
            }
            TgItem.OTA_REPO -> showInputDialog(
                title = LocaleController.getString(R.string.DrawOtaRepo),
                subtitle = "owner/repo (например DrovoseKMark/tg-mod)",
                currentValue = TgConfig.otaRepo
            ) { value ->
                TgConfig.otaRepo = value
                listView?.adapter?.update(true)
            }
            TgItem.OTA_TOKEN -> showInputDialog(
                title = LocaleController.getString(R.string.DrawOtaToken),
                subtitle = "Оставьте пустым для публичного репозитория",
                currentValue = TgConfig.otaToken
            ) { value ->
                TgConfig.otaToken = value
                listView?.adapter?.update(true)
            }
            TgItem.EXPORT_SETTINGS -> {
                val activity = parentActivity ?: return
                val ok = AyuSettingsTransfer.exportAndShare(activity)
                if (!ok) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Не удалось экспортировать настройки").show()
                }
            }
            TgItem.IMPORT_SETTINGS -> {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, AyuSettingsTransfer.REQUEST_IMPORT_SETTINGS)
            }
            TgItem.CLEAR_CACHE_FAST -> {
                val activity = parentActivity ?: return
                Thread {
                    var freed = 0L
                    fun cleanDir(dir: java.io.File?) {
                        if (dir == null || !dir.exists()) return
                        dir.listFiles()?.forEach { f ->
                            if (f.isDirectory) {
                                cleanDir(f)
                                f.delete()
                            } else {
                                val len = f.length()
                                if (f.delete()) freed += len
                            }
                        }
                    }
                    cleanDir(activity.cacheDir)
                    cleanDir(activity.externalCacheDir)
                    val mb = freed / (1024.0 * 1024.0)
                    AndroidUtilities.runOnUIThread {
                        BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.info,
                            String.format(java.util.Locale.US, "Кэш очищен: освобождено %.1f МБ", mb)
                        ).show()
                    }
                }.start()
            }
            else -> Unit
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode == AyuSettingsTransfer.REQUEST_IMPORT_SETTINGS && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val activity = parentActivity ?: return
            val msg = AyuSettingsTransfer.handleImportUri(activity, parentLayout, uri)
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show()
            listView?.adapter?.update(true)
        }
    }

    private fun getVpnNotificationModeLabel(): String = when (TgConfig.vpnNotificationMode) {
        1 -> "Каждую минуту (живой статус)"
        2 -> "Экономно (раз в 15 минут)"
        else -> "Тихое (минимум, без обновлений)"
    }

    private fun showVpnNotificationModeDialog() {
        val context = parentActivity ?: return
        val options = arrayOf(
            "Тихое (минимум, без обновлений)",
            "Обновлять каждую минуту (время и пинг)",
            "Экономно (раз в 15 минут)"
        )
        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle("Уведомление VPN в шторке")
                .setItems(options) { _, which ->
                    TgConfig.vpnNotificationMode = which
                    NotificationsService.reconcileServiceState(context)
                    listView?.adapter?.update(true)
                    if (which == 0) {
                        BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.info,
                            "Android 14 требует системный значок VPN-сервиса; чтобы скрыть его совсем, отключите канал в настройках уведомлений"
                        ).show()
                    }
                }
                .create()
        )
    }

    private fun showQuietTimePicker(isStart: Boolean) {
        val context = parentActivity ?: return
        val current = if (isStart) TgConfig.quietHoursStartMinutes else TgConfig.quietHoursEndMinutes
        val hour = current / 60
        val minute = current % 60
        showDialog(
            TimePickerDialog(
                context,
                { _, selectedHour, selectedMinute ->
                    val total = selectedHour * 60 + selectedMinute
                    if (isStart) {
                        TgConfig.quietHoursStartMinutes = total
                    } else {
                        TgConfig.quietHoursEndMinutes = total
                    }
                    NotificationsService.reconcileServiceState(context)
                    listView?.adapter?.update(true)
                },
                hour,
                minute,
                true
            )
        )
    }

    private fun showCameraFlipDialog() {
        val context = parentActivity ?: return
        val options = arrayOf(
            LocaleController.getString(R.string.DrawCameraFlipTapAndSwipe),
            LocaleController.getString(R.string.DrawCameraFlipSwipeOnly),
            LocaleController.getString(R.string.DrawCameraFlipTapOnly),
            LocaleController.getString(R.string.DrawCameraFlipButtonOnly)
        )
        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle(LocaleController.getString(R.string.DrawCameraFlipMode))
                .setItems(options) { _, which ->
                    TgConfig.cameraFlipGestureMode = which
                    listView?.adapter?.update(true)
                }
                .create()
        )
    }

    private fun showInputDialog(
        title: String,
        subtitle: String,
        currentValue: String,
        onSave: (String) -> Unit
    ) {
        val context = parentActivity ?: return
        val editText = EditTextBoldCursor(context).apply {
            setText(currentValue)
            setSelection(currentValue.length)
            setTextSize(16f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText))
            setSingleLine(true)
            background = Theme.createEditTextDrawable(context, true)
        }
        val container = FrameLayout(context).apply {
            addView(
                editText,
                LayoutHelper.createFrame(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.WRAP_CONTENT.toFloat(),
                    0,
                    24f,
                    8f,
                    24f,
                    8f
                )
            )
        }
        val dialog = AlertDialog.Builder(context, resourceProvider)
            .setTitle(title)
            .setMessage(subtitle)
            .setView(container)
            .setPositiveButton(LocaleController.getString(R.string.Save)) { _, _ ->
                onSave(editText.text?.toString()?.trim() ?: "")
            }
            .setNeutralButton(LocaleController.getString(R.string.DrawLocalNameReset)) { _, _ ->
                onSave("")
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        AndroidUtilities.runOnUIThread({
            editText.requestFocus()
            AndroidUtilities.showKeyboard(editText)
        }, 120)
    }
}