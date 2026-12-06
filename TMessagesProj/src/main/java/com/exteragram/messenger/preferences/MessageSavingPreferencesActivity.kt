package com.exteragram.messenger.preferences

import android.view.View
import com.radolyn.ayugram.AyuConfig
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class MessageSavingPreferencesActivity : BasePreferencesActivity() {
    private enum class SavingItem {
        SAVE_MEDIA,
        IN_PRIVATE_CHATS,
        IN_PUBLIC_CHANNELS,
        IN_PRIVATE_CHANNELS,
        IN_PUBLIC_GROUPS,
        IN_PRIVATE_GROUPS,
        SAVE_MEDIA_NOTIFICATION,
        SAVE_FOR_BOTS,
        SAVE_FOR_NOTIFICATIONS,
        SAVE_READ_HISTORY
    }

    override fun getTitle(): String = LocaleController.getString(R.string.MessageSavingBtn)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.MessageSavingMediaHeader)))
        items.add(uCheck(SavingItem.SAVE_MEDIA, LocaleController.getString(R.string.MessageSavingSaveMedia), AyuConfig.saveMedia))
        if (AyuConfig.saveMedia) {
            items.add(uCheck(SavingItem.IN_PRIVATE_CHATS, LocaleController.getString(R.string.MessageSavingSaveMediaInPrivateChats), AyuConfig.saveMediaInPrivateChats))
            items.add(uCheck(SavingItem.IN_PUBLIC_CHANNELS, LocaleController.getString(R.string.MessageSavingSaveMediaInPublicChannels), AyuConfig.saveMediaInPublicChannels))
            items.add(uCheck(SavingItem.IN_PRIVATE_CHANNELS, LocaleController.getString(R.string.MessageSavingSaveMediaInPrivateChannels), AyuConfig.saveMediaInPrivateChannels))
            items.add(uCheck(SavingItem.IN_PUBLIC_GROUPS, LocaleController.getString(R.string.MessageSavingSaveMediaInPublicGroups), AyuConfig.saveMediaInPublicGroups))
            items.add(uCheck(SavingItem.IN_PRIVATE_GROUPS, LocaleController.getString(R.string.MessageSavingSaveMediaInPrivateGroups), AyuConfig.saveMediaInPrivateGroups))
            items.add(uCheck(SavingItem.SAVE_MEDIA_NOTIFICATION, LocaleController.getString(R.string.MessageSavingNotification), AyuConfig.saveMediaNotification))
        }
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.MessageSavingOtherHeader)))
        items.add(uCheck(SavingItem.SAVE_FOR_BOTS, LocaleController.getString(R.string.SaveDeletedMessageForBots), AyuConfig.saveDeletedMessageForBot))
        items.add(uCheck(SavingItem.SAVE_FOR_NOTIFICATIONS, LocaleController.getString(R.string.SaveForNotifications), AyuConfig.saveForNotifications))
        items.add(uCheck(SavingItem.SAVE_READ_HISTORY, LocaleController.getString(R.string.SaveReadHistory), AyuConfig.saveReadHistory))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val clicked = SavingItem.entries.getOrNull(item.id - 1) ?: return
        when (clicked) {
            SavingItem.SAVE_MEDIA -> {
                AyuConfig.saveMedia = !AyuConfig.saveMedia
                AyuConfig.putBoolean("saveMedia", AyuConfig.saveMedia)
                listView?.adapter?.update(true)
            }
            SavingItem.IN_PRIVATE_CHATS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaInPrivateChats = !AyuConfig.saveMediaInPrivateChats
                AyuConfig.putBoolean("saveMediaInPrivateChats", AyuConfig.saveMediaInPrivateChats)
            }
            SavingItem.IN_PUBLIC_CHANNELS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaInPublicChannels = !AyuConfig.saveMediaInPublicChannels
                AyuConfig.putBoolean("saveMediaInPublicChannels", AyuConfig.saveMediaInPublicChannels)
            }
            SavingItem.IN_PRIVATE_CHANNELS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaInPrivateChannels = !AyuConfig.saveMediaInPrivateChannels
                AyuConfig.putBoolean("saveMediaInPrivateChannels", AyuConfig.saveMediaInPrivateChannels)
            }
            SavingItem.IN_PUBLIC_GROUPS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaInPublicGroups = !AyuConfig.saveMediaInPublicGroups
                AyuConfig.putBoolean("saveMediaInPublicGroups", AyuConfig.saveMediaInPublicGroups)
            }
            SavingItem.IN_PRIVATE_GROUPS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaInPrivateGroups = !AyuConfig.saveMediaInPrivateGroups
                AyuConfig.putBoolean("saveMediaInPrivateGroups", AyuConfig.saveMediaInPrivateGroups)
            }
            SavingItem.SAVE_MEDIA_NOTIFICATION -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveMediaNotification = !AyuConfig.saveMediaNotification
                AyuConfig.putBoolean("saveMediaNotification", AyuConfig.saveMediaNotification)
            }
            SavingItem.SAVE_FOR_BOTS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveDeletedMessageForBot = !AyuConfig.saveDeletedMessageForBot
                AyuConfig.putBoolean("saveDeletedMessageForBot", AyuConfig.saveDeletedMessageForBot)
            }
            SavingItem.SAVE_FOR_NOTIFICATIONS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveForNotifications = !AyuConfig.saveForNotifications
                AyuConfig.putBoolean("saveForNotifications", AyuConfig.saveForNotifications)
            }
            SavingItem.SAVE_READ_HISTORY -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.saveReadHistory = !AyuConfig.saveReadHistory
                AyuConfig.putBoolean("saveReadHistory", AyuConfig.saveReadHistory)
            }
        }
    }
}
