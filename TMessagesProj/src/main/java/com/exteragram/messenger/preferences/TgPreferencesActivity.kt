package com.exteragram.messenger.preferences

import android.view.View
import com.exteragram.messenger.cameraStabilization
import com.exteragram.messenger.extendedFramesPerSecond
import com.exteragram.messenger.preferOriginalQuality
import org.telegram.messenger.BuildVars
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class TgPreferencesActivity : BasePreferencesActivity() {
    private enum class TgItem {
        HEADER_CORE,
        UNLIMITED_FORWARD,
        SKIP_CALL_CONFIRM,
        SHOW_BADGE,
        HEADER_MEDIA,
        MAX_ROUND_QUALITY,
        UNLIMITED_ROUND_DURATION,
        SEAMLESS_CAMERA_SWITCH,
        OPTIMIZE_VIDEO_QUALITY,
        ROUND_60FPS,
        CAMERA_STABILIZATION,
        PREFER_ORIGINAL_STREAM,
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

        items.add(UItem.asHeader(LocaleController.getString(R.string.TgMediaHeader)))
        items.add(
            uCheck(
                TgItem.MAX_ROUND_QUALITY,
                LocaleController.getString(R.string.TgMaxRoundVideoQuality),
                TgConfig.maxRoundVideoQuality,
                LocaleController.getString(R.string.TgMaxRoundVideoQualityInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.UNLIMITED_ROUND_DURATION,
                LocaleController.getString(R.string.TgUnlimitedRoundVideoDuration),
                TgConfig.unlimitedRoundVideoDuration,
                LocaleController.getString(R.string.TgUnlimitedRoundVideoDurationInfo)
            )
        )
        items.add(
            uCheck(
                TgItem.SEAMLESS_CAMERA_SWITCH,
                LocaleController.getString(R.string.TgSeamlessCameraSwitch),
                TgConfig.seamlessCameraSwitch,
                LocaleController.getString(R.string.TgSeamlessCameraSwitchInfo)
            )
        )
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
        items.add(
            UItem.asShadow(
                LocaleController.getString(R.string.TgPreferencesPlaceholderInfo) +
                    "\n\n" +
                    LocaleController.formatString(R.string.TgPreferencesVersionInfo, BuildVars.BUILD_VERSION_STRING)
            )
        )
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
            else -> Unit
        }
    }
}
