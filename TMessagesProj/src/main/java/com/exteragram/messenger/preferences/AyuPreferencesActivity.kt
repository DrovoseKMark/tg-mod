package com.exteragram.messenger.preferences

import android.view.View
import android.widget.FrameLayout
import com.radolyn.ayugram.AyuConfig
import com.radolyn.ayugram.AyuConstants
import com.radolyn.ayugram.messages.AyuMessagesController
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class AyuPreferencesActivity : BasePreferencesActivity() {
    private enum class AyuItem {
        SEND_READ_PACKETS,
        SEND_ONLINE_PACKETS,
        SEND_UPLOAD_PROGRESS,
        SEND_OFFLINE_AFTER_ONLINE,
        MARK_READ_AFTER_SEND,
        USE_SCHEDULED_MESSAGES,
        SAVE_DELETED_MESSAGES,
        SAVE_MESSAGES_HISTORY,
        MESSAGE_SAVING,
        REGEX_FILTERS,
        DISABLE_ADS,
        LOCAL_PREMIUM,
        GHOST_IN_DRAWER,
        KILL_IN_DRAWER,
        KEEP_ALIVE_SERVICE,
        DELETED_MARK_TEXT,
        EDITED_MARK_TEXT,
        FADE_DELETED_MESSAGES,
        SHOW_FROM_CHANNEL,
        CLEAR_DATABASE
    }

    override fun getTitle(): String = LocaleController.getString(R.string.AyuPreferences)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.GhostEssentialsHeader)))
        items.add(uCheck(AyuItem.SEND_READ_PACKETS, LocaleController.getString(R.string.SendReadPackets), AyuConfig.sendReadPackets))
        items.add(uCheck(AyuItem.SEND_ONLINE_PACKETS, LocaleController.getString(R.string.SendOnlinePackets), AyuConfig.sendOnlinePackets))
        items.add(uCheck(AyuItem.SEND_UPLOAD_PROGRESS, LocaleController.getString(R.string.SendUploadProgress), AyuConfig.sendUploadProgress))
        items.add(uCheck(AyuItem.SEND_OFFLINE_AFTER_ONLINE, LocaleController.getString(R.string.SendOfflinePacketAfterOnline), AyuConfig.sendOfflinePacketAfterOnline))
        items.add(uCheck(AyuItem.MARK_READ_AFTER_SEND, LocaleController.getString(R.string.MarkReadAfterSend), AyuConfig.markReadAfterSend))
        items.add(
            uCheck(
                AyuItem.USE_SCHEDULED_MESSAGES,
                LocaleController.getString(R.string.UseScheduledMessages),
                AyuConfig.useScheduledMessages,
                LocaleController.getString(R.string.UseScheduledMessagesInfo)
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.SpyEssentialsHeader)))
        items.add(uCheck(AyuItem.SAVE_DELETED_MESSAGES, LocaleController.getString(R.string.SaveDeletedMessages), AyuConfig.saveDeletedMessages))
        items.add(uCheck(AyuItem.SAVE_MESSAGES_HISTORY, LocaleController.getString(R.string.SaveMessagesHistory), AyuConfig.saveMessagesHistory))
        items.add(uButton(AyuItem.MESSAGE_SAVING, LocaleController.getString(R.string.MessageSavingBtn), R.drawable.msg_saved))
        items.add(
            uButton(
                AyuItem.REGEX_FILTERS,
                LocaleController.getString(R.string.RegexFilters),
                R.drawable.msg_filter,
                AyuConfig.getRegexFilters().size.toString()
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.QoLTogglesHeader)))
        items.add(uCheck(AyuItem.DISABLE_ADS, LocaleController.getString(R.string.DisableAds), AyuConfig.disableAds))
        items.add(uCheck(AyuItem.LOCAL_PREMIUM, LocaleController.getString(R.string.LocalPremium), AyuConfig.localPremium))
        items.add(uCheck(AyuItem.GHOST_IN_DRAWER, LocaleController.getString(R.string.ShowGhostToggleInDrawer), AyuConfig.showGhostToggleInDrawer))
        items.add(uCheck(AyuItem.KILL_IN_DRAWER, LocaleController.getString(R.string.ShowKillButtonInDrawer), AyuConfig.showKillButtonInDrawer))
        items.add(
            uCheck(
                AyuItem.KEEP_ALIVE_SERVICE,
                LocaleController.getString(R.string.KeepAliveService),
                AyuConfig.keepAliveService,
                LocaleController.getString(R.string.KeepAliveServiceInfo)
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.CustomizationHeader)))
        items.add(
            uButton(
                AyuItem.DELETED_MARK_TEXT,
                LocaleController.getString(R.string.DeletedMarkText),
                R.drawable.msg_delete,
                AyuConfig.getDeletedMark()
            )
        )
        items.add(
            uButton(
                AyuItem.EDITED_MARK_TEXT,
                LocaleController.getString(R.string.EditedMarkText),
                R.drawable.msg_edit,
                AyuConfig.getEditedMark()
            )
        )
        items.add(
            uCheck(
                AyuItem.FADE_DELETED_MESSAGES,
                LocaleController.getString(R.string.AyuDeletedStyle),
                AyuConfig.fadeDeletedMessages,
                LocaleController.getString(R.string.AyuDeletedStyleInfo)
            )
        )
        items.add(uCheck(AyuItem.SHOW_FROM_CHANNEL, LocaleController.getString(R.string.ShowFromChannel), AyuConfig.showFromChannel))
        items.add(UItem.asShadow(null))

        items.add(
            uButton(
                AyuItem.CLEAR_DATABASE,
                LocaleController.getString(R.string.ClearAyuDatabase),
                R.drawable.msg_clear,
                red = true
            )
        )
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val clicked = AyuItem.entries.getOrNull(item.id - 1) ?: return
        when (clicked) {
            AyuItem.SEND_READ_PACKETS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.sendReadPackets = !AyuConfig.sendReadPackets
                AyuConfig.putBoolean("sendReadPackets", AyuConfig.sendReadPackets)
            }
            AyuItem.SEND_ONLINE_PACKETS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.sendOnlinePackets = !AyuConfig.sendOnlinePackets
                AyuConfig.putBoolean("sendOnlinePackets", AyuConfig.sendOnlinePackets)
            }
            AyuItem.SEND_UPLOAD_PROGRESS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.sendUploadProgress = !AyuConfig.sendUploadProgress
                AyuConfig.putBoolean("sendUploadProgress", AyuConfig.sendUploadProgress)
            }
            AyuItem.SEND_OFFLINE_AFTER_ONLINE -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.sendOfflinePacketAfterOnline = !AyuConfig.sendOfflinePacketAfterOnline
                AyuConfig.putBoolean("sendOfflinePacketAfterOnline", AyuConfig.sendOfflinePacketAfterOnline)
            }
            AyuItem.MARK_READ_AFTER_SEND -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.markReadAfterSend = !AyuConfig.markReadAfterSend
                AyuConfig.putBoolean("markReadAfterSend", AyuConfig.markReadAfterSend)
            }
            AyuItem.USE_SCHEDULED_MESSAGES -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.useScheduledMessages = !AyuConfig.useScheduledMessages
                AyuConfig.putBoolean("useScheduledMessages", AyuConfig.useScheduledMessages)
            }
            AyuItem.SAVE_DELETED_MESSAGES -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveDeletedMessages = !AyuConfig.saveDeletedMessages
                AyuConfig.putBoolean("saveDeletedMessages", AyuConfig.saveDeletedMessages)
            }
            AyuItem.SAVE_MESSAGES_HISTORY -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMessagesHistory = !AyuConfig.saveMessagesHistory
                AyuConfig.putBoolean("saveMessagesHistory", AyuConfig.saveMessagesHistory)
            }
            AyuItem.MESSAGE_SAVING -> presentFragment(MessageSavingPreferencesActivity())
            AyuItem.REGEX_FILTERS -> presentFragment(RegexFiltersPreferencesActivity())
            AyuItem.DISABLE_ADS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.disableAds = !AyuConfig.disableAds
                AyuConfig.putBoolean("disableAds", AyuConfig.disableAds)
            }
            AyuItem.LOCAL_PREMIUM -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.localPremium = !AyuConfig.localPremium
                AyuConfig.putBoolean("localPremium", AyuConfig.localPremium)
            }
            AyuItem.GHOST_IN_DRAWER -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.showGhostToggleInDrawer = !AyuConfig.showGhostToggleInDrawer
                AyuConfig.putBoolean("showGhostToggleInDrawer", AyuConfig.showGhostToggleInDrawer)
            }
            AyuItem.KILL_IN_DRAWER -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.showKillButtonInDrawer = !AyuConfig.showKillButtonInDrawer
                AyuConfig.putBoolean("showKillButtonInDrawer", AyuConfig.showKillButtonInDrawer)
            }
            AyuItem.KEEP_ALIVE_SERVICE -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.keepAliveService = !AyuConfig.keepAliveService
                AyuConfig.putBoolean("keepAliveService", AyuConfig.keepAliveService)
                ApplicationLoader.startPushService()
            }
            AyuItem.DELETED_MARK_TEXT -> showMarkEditDialog(
                title = LocaleController.getString(R.string.DeletedMarkText),
                subtitle = LocaleController.getString(R.string.ChangeDeletedMarkInfo),
                currentValue = AyuConfig.getDeletedMark(),
                defaultValue = AyuConstants.DEFAULT_DELETED_MARK
            ) { value ->
                AyuConfig.deletedMarkText = value
                AyuConfig.putString("deletedMarkText", value)
                listView?.adapter?.update(true)
            }
            AyuItem.EDITED_MARK_TEXT -> showMarkEditDialog(
                title = LocaleController.getString(R.string.EditedMarkText),
                subtitle = LocaleController.getString(R.string.ChangeEditedMarkInfo),
                currentValue = AyuConfig.getEditedMark(),
                defaultValue = ""
            ) { value ->
                AyuConfig.editedMarkText = value
                AyuConfig.putString("editedMarkText", value)
                listView?.adapter?.update(true)
            }
            AyuItem.FADE_DELETED_MESSAGES -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.fadeDeletedMessages = !AyuConfig.fadeDeletedMessages
                AyuConfig.putBoolean("fadeDeletedMessages", AyuConfig.fadeDeletedMessages)
            }
            AyuItem.SHOW_FROM_CHANNEL -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.showFromChannel = !AyuConfig.showFromChannel
                AyuConfig.putBoolean("showFromChannel", AyuConfig.showFromChannel)
            }
            AyuItem.CLEAR_DATABASE -> showClearDatabaseDialog()
        }
    }

    private fun showMarkEditDialog(
        title: String,
        subtitle: String,
        currentValue: String,
        defaultValue: String,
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
                val text = editText.text?.toString()?.trim() ?: defaultValue
                onSave(if (text.isEmpty() && defaultValue.isNotEmpty()) defaultValue else text)
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        AndroidUtilities.showKeyboard(editText)
    }

    private fun showClearDatabaseDialog() {
        val context = parentActivity ?: return
        val dialog = AlertDialog.Builder(context, resourceProvider)
            .setTitle(LocaleController.getString(R.string.ClearAyuDatabase))
            .setMessage(LocaleController.getString(R.string.ClearAyuDatabaseConfirm))
            .setPositiveButton(LocaleController.getString(R.string.ClearHistory)) { _, _ ->
                AyuMessagesController.getInstance().clean()
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.ic_delete, LocaleController.getString(R.string.AyuDatabaseCleared))
                    .show()
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
    }
}
