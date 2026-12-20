package com.exteragram.messenger.preferences

import android.view.View
import com.exteragram.messenger.preferences.appearance.AppNavigationPreferencesActivity
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class DrawGramUiEditorActivity : BasePreferencesActivity() {
    companion object {
        private const val ID_SEARCH_POS = 1
        private const val ID_HIDE_TOP_MENU = 2
        private const val ID_HIDE_SETTINGS_TAB = 3
        private const val ID_HIDE_PROFILE_TAB = 4
        private const val ID_OPEN_DRAWER_EDITOR = 5
        private const val ID_RESET_UI = 6
        private const val ID_TAB_BASE = 100
    }

    private val currentOrder = ArrayList<Int>()

    override fun getTitle(): String = "Редактор интерфейса"

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        currentOrder.clear()
        TgConfig.getBottomTabsOrderArray().forEach { currentOrder.add(it) }

        items.add(UItem.asHeader("Порядок нижних вкладок (нажмите, чтобы сдвинуть)"))
        for (i in currentOrder.indices) {
            val tabId = currentOrder[i]
            val hiddenNote = when (tabId) {
                2 -> if (TgConfig.hideSettingsTab) " · скрыта" else ""
                4 -> if (TgConfig.hideProfileTab) " · скрыта" else ""
                else -> ""
            }
            items.add(
                uButton(
                    id = ID_TAB_BASE + tabId,
                    text = "${i + 1}. ${getTabLabel(tabId)}$hiddenNote",
                    icon = getTabIcon(tabId),
                    value = "Изменить"
                )
            )
        }
        items.add(
            UItem.asShadow("Нажмите на вкладку, чтобы передвинуть её влево/вправо или в начало/конец. Изменения применяются после перезапуска или пересборки экрана.")
        )

        items.add(UItem.asHeader("Видимость и расположение кнопок"))
        items.add(
            uButton(
                id = ID_SEARCH_POS,
                text = "Кнопка поиска (лупа) внизу",
                icon = R.drawable.outline_header_search,
                value = getSearchPosLabel()
            )
        )
        items.add(
            uCheck(
                id = ID_HIDE_TOP_MENU,
                text = "Скрыть меню (⋮) в шапке чатов",
                checked = TgConfig.hideTopMenuButton
            )
        )
        items.add(
            uCheck(
                id = ID_HIDE_SETTINGS_TAB,
                text = "Скрыть вкладку «Настройки»",
                checked = TgConfig.hideSettingsTab,
                subtext = "В настройки всегда можно попасть через меню или профиль"
            )
        )
        items.add(
            uCheck(
                id = ID_HIDE_PROFILE_TAB,
                text = "Скрыть вкладку «Профиль»",
                checked = TgConfig.hideProfileTab
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader("Боковое меню и сброс"))
        items.add(
            uButton(
                id = ID_OPEN_DRAWER_EDITOR,
                text = "Редактор бокового меню (перетаскивание)",
                icon = R.drawable.msg_list,
                subtext = "Штатный drag-and-drop редактор пунктов меню exteraGram"
            )
        )
        items.add(
            uButton(
                id = ID_RESET_UI,
                text = "Сбросить расположение по умолчанию",
                icon = R.drawable.msg_retry,
                red = true
            )
        )
        items.add(UItem.asShadow("Вкладка «Чаты» всегда остаётся доступной, чтобы нельзя было случайно заблокировать вход в чаты."))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == ID_SEARCH_POS -> showSearchPositionDialog()
            item.id == ID_HIDE_TOP_MENU -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideTopMenuButton = !TgConfig.hideTopMenuButton
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            item.id == ID_HIDE_SETTINGS_TAB -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideSettingsTab = !TgConfig.hideSettingsTab
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            item.id == ID_HIDE_PROFILE_TAB -> toggleBooleanSettingAndRefresh(item) {
                TgConfig.hideProfileTab = !TgConfig.hideProfileTab
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            item.id == ID_OPEN_DRAWER_EDITOR -> presentFragment(AppNavigationPreferencesActivity())
            item.id == ID_RESET_UI -> {
                TgConfig.resetUiCustomization()
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Расположение элементов сброшено").show()
                listView?.adapter?.update(true)
            }
            item.id in ID_TAB_BASE..(ID_TAB_BASE + 5) -> {
                showMoveTabDialog(item.id - ID_TAB_BASE)
            }
        }
    }

    private fun showSearchPositionDialog() {
        val context = parentActivity ?: return
        val options = arrayOf("Справа от вкладок", "Слева от вкладок", "Скрыта")
        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle("Кнопка поиска (лупа)")
                .setItems(options) { _, which ->
                    TgConfig.bottomSearchPosition = which
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                    listView?.adapter?.update(true)
                }
                .create()
        )
    }

    private fun showMoveTabDialog(tabId: Int) {
        val context = parentActivity ?: return
        val idx = currentOrder.indexOf(tabId)
        if (idx < 0) return
        val actions = ArrayList<String>()
        val callbacks = ArrayList<() -> Unit>()

        if (idx > 0) {
            actions.add("← Сдвинуть левее")
            callbacks.add { moveTab(idx, idx - 1) }
            actions.add("⤒ В самое начало")
            callbacks.add { moveTab(idx, 0) }
        }
        if (idx < currentOrder.lastIndex) {
            actions.add("→ Сдвинуть правее")
            callbacks.add { moveTab(idx, idx + 1) }
            actions.add("⤓ В самый конец")
            callbacks.add { moveTab(idx, currentOrder.lastIndex) }
        }
        if (tabId == 2) {
            actions.add(if (TgConfig.hideSettingsTab) "Показать вкладку" else "Скрыть вкладку")
            callbacks.add {
                TgConfig.hideSettingsTab = !TgConfig.hideSettingsTab
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                listView?.adapter?.update(true)
            }
        } else if (tabId == 4) {
            actions.add(if (TgConfig.hideProfileTab) "Показать вкладку" else "Скрыть вкладку")
            callbacks.add {
                TgConfig.hideProfileTab = !TgConfig.hideProfileTab
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                listView?.adapter?.update(true)
            }
        }
        if (actions.isEmpty()) return

        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle(getTabLabel(tabId))
                .setItems(actions.toTypedArray()) { _, which ->
                    callbacks[which]()
                }
                .create()
        )
    }

    private fun moveTab(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex !in currentOrder.indices || toIndex !in currentOrder.indices) return
        val item = currentOrder.removeAt(fromIndex)
        currentOrder.add(toIndex, item)
        TgConfig.setBottomTabsOrderList(currentOrder)
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Порядок сохранён").show()
        listView?.adapter?.update(true)
    }

    private fun getSearchPosLabel(): String = when (TgConfig.bottomSearchPosition) {
        1 -> "Слева от вкладок"
        2 -> "Скрыта"
        else -> "Справа от вкладок"
    }

    private fun getTabLabel(tabId: Int): String = when (tabId) {
        0 -> "Чаты"
        1 -> "Контакты"
        2 -> "Настройки"
        3 -> "Звонки"
        4 -> "Профиль"
        5 -> "Лента"
        else -> "Вкладка $tabId"
    }

    private fun getTabIcon(tabId: Int): Int = when (tabId) {
        0 -> R.drawable.msg_list
        1 -> R.drawable.msg_contacts
        2 -> R.drawable.msg_settings
        3 -> R.drawable.msg_calls
        4 -> R.drawable.msg_edit
        5 -> R.drawable.msg_channel
        else -> R.drawable.msg_list
    }
}