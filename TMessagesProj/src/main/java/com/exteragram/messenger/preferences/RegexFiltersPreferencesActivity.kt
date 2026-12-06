package com.exteragram.messenger.preferences

import android.view.View
import android.widget.LinearLayout
import com.radolyn.ayugram.AyuConfig
import com.radolyn.ayugram.AyuFilter
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.CheckBoxCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList
import java.util.regex.Pattern

class RegexFiltersPreferencesActivity : BasePreferencesActivity() {
    companion object {
        private const val ID_ENABLE_IN_CHATS = 100
        private const val ID_ADD_FILTER = 101
        private const val ID_FILTER_BASE = 1000
    }

    override fun getTitle(): String = LocaleController.getString(R.string.RegexFilters)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            uCheck(
                ID_ENABLE_IN_CHATS,
                LocaleController.getString(R.string.RegexFiltersEnableInChats),
                AyuConfig.regexFiltersInChats
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.RegexFiltersHeader)))
        items.add(
            uButton(
                ID_ADD_FILTER,
                LocaleController.getString(R.string.RegexFiltersAdd),
                R.drawable.msg_add
            )
        )

        val filters = AyuConfig.getRegexFilters()
        if (filters.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.RegexFiltersPlaceholder)))
        } else {
            filters.forEachIndexed { index, filter ->
                val sub = if (filter.caseInsensitive) {
                    LocaleController.getString(R.string.RegexFiltersCaseInsensitive)
                } else {
                    null
                }
                items.add(
                    uCheck(
                        ID_FILTER_BASE + index,
                        filter.text,
                        filter.enabled,
                        sub
                    )
                )
            }
            items.add(UItem.asShadow(null))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == ID_ENABLE_IN_CHATS -> toggleBooleanSettingAndRefresh(item) {
                AyuConfig.regexFiltersInChats = !AyuConfig.regexFiltersInChats
                AyuConfig.putBoolean("regexFiltersInChats", AyuConfig.regexFiltersInChats)
            }
            item.id == ID_ADD_FILTER -> showFilterDialog(null, -1)
            item.id >= ID_FILTER_BASE -> {
                val index = item.id - ID_FILTER_BASE
                val filters = AyuConfig.getRegexFilters()
                if (index in filters.indices) {
                    toggleBooleanSettingAndRefresh(item) {
                        filters[index].enabled = !filters[index].enabled
                        AyuConfig.saveRegexFilters()
                        AyuFilter.invalidateCache()
                    }
                }
            }
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id < ID_FILTER_BASE) {
            return super.onLongClick(item, view, position, x, y)
        }
        val index = item.id - ID_FILTER_BASE
        val filters = AyuConfig.getRegexFilters()
        if (index !in filters.indices) {
            return false
        }
        ItemOptions.makeOptions(this, view)
            .add(R.drawable.msg_edit, LocaleController.getString(R.string.RegexFiltersEdit)) {
                showFilterDialog(filters[index], index)
            }
            .add(R.drawable.msg_delete, LocaleController.getString(R.string.RegexFiltersDelete), true) {
                filters.removeAt(index)
                AyuConfig.saveRegexFilters()
                AyuFilter.invalidateCache()
                listView?.adapter?.update(true)
            }
            .show()
        return true
    }

    private fun showFilterDialog(existing: AyuConfig.RegexFilter?, index: Int) {
        val context = parentActivity ?: return
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AndroidUtilities.dp(24f), AndroidUtilities.dp(8f), AndroidUtilities.dp(24f), 0)
        }
        val editText = EditTextBoldCursor(context).apply {
            setText(existing?.text ?: "")
            hint = LocaleController.getString(R.string.RegexFilterPatternHint)
            setTextSize(16f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText))
            background = Theme.createEditTextDrawable(context, true)
        }
        layout.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        var caseInsensitive = existing?.caseInsensitive ?: true
        val checkBox = CheckBoxCell(context, 1).apply {
            setText(LocaleController.getString(R.string.RegexFiltersCaseInsensitive), "", caseInsensitive, false)
            setOnClickListener {
                caseInsensitive = !caseInsensitive
                setChecked(caseInsensitive, true)
            }
        }
        layout.addView(checkBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0f, 8f, 0f, 0f))

        val dialog = AlertDialog.Builder(context, resourceProvider)
            .setTitle(
                LocaleController.getString(
                    if (existing == null) R.string.RegexFiltersAdd else R.string.RegexFiltersEdit
                )
            )
            .setView(layout)
            .setPositiveButton(LocaleController.getString(R.string.Save)) { _, _ ->
                val raw = editText.text?.toString()?.trim().orEmpty()
                if (raw.isEmpty()) {
                    return@setPositiveButton
                }
                try {
                    Pattern.compile(raw)
                } catch (e: Throwable) {
                    BulletinFactory.of(this)
                        .createErrorBulletin(LocaleController.getString(R.string.RegexFilterInvalid))
                        .show()
                    return@setPositiveButton
                }
                val filters = AyuConfig.getRegexFilters()
                if (existing != null && index in filters.indices) {
                    filters[index].text = raw
                    filters[index].caseInsensitive = caseInsensitive
                } else {
                    filters.add(AyuConfig.RegexFilter(raw, caseInsensitive, true, 0L))
                }
                AyuConfig.saveRegexFilters()
                AyuFilter.invalidateCache()
                listView?.adapter?.update(true)
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
        AndroidUtilities.showKeyboard(editText)
    }
}
