package com.exteragram.messenger.vpn

import android.text.InputType
import android.view.Gravity
import android.widget.FrameLayout
import com.exteragram.messenger.preferences.TgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper

/**
 * Shared dialogs for configuring the embedded sing-box VLESS VPN from
 * DrawGram Settings as well as the pre-auth LoginActivity menu.
 */
object DrawGramVpnDialogs {

    @JvmStatic
    fun showQuickVpnMenu(fragment: BaseFragment?, onUpdated: Runnable?) {
        showQuickVpnMenu(fragment) { onUpdated?.run() }
    }

    @JvmStatic
    fun showQuickVpnMenu(fragment: BaseFragment?, onUpdated: (() -> Unit)? = null) {
        val context = fragment?.parentActivity ?: return
        val status = DrawGramVpnManager.getStatusSummary()
        val nodesCount = DrawGramVpnManager.getCachedNodes().size
        val toggleTitle = if (TgConfig.vpnEnabled) {
            "Выключить VLESS VPN (сейчас: $status)"
        } else {
            "Включить VLESS VPN"
        }
        val items = arrayOf(
            toggleTitle,
            "Подписка / ключи",
            "Выбрать сервер ($nodesCount)",
            "User-Agent: ${TgConfig.getSelectedVpnUserAgentLabel()}",
            "Обновить и проверить пинг"
        )
        fragment.showDialog(
            AlertDialog.Builder(context, fragment.resourceProvider)
                .setTitle("Встроенный VPN (только для DrawGram)")
                .setItems(items) { _, which ->
                    when (which) {
                        0 -> {
                            if (!TgConfig.vpnEnabled && TgConfig.vpnSubUrl.isEmpty() && nodesCount == 0) {
                                if (TgConfig.vpnFreeChannel.isNotEmpty()) {
                                    refreshWithProgress(fragment, TgConfig.vpnFreeChannel, enableAfter = true, onUpdated = onUpdated)
                                } else {
                                    showSubInputDialog(fragment, onUpdated)
                                }
                            } else {
                                TgConfig.vpnEnabled = !TgConfig.vpnEnabled
                                if (TgConfig.vpnEnabled) {
                                    DrawGramVpnManager.startOrRestartAsync(false) { _, msg ->
                                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, msg).show()
                                        onUpdated?.invoke()
                                    }
                                } else {
                                    DrawGramVpnManager.stopAsync {
                                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, "VPN выключен").show()
                                        onUpdated?.invoke()
                                    }
                                }
                                onUpdated?.invoke()
                            }
                        }
                        1 -> showSubInputDialog(fragment, onUpdated)
                        2 -> showServerPickerDialog(fragment, onUpdated)
                        3 -> showUserAgentPickerDialog(fragment, onUpdated)
                        4 -> refreshWithProgress(fragment, TgConfig.vpnSubUrl, TgConfig.vpnEnabled, onUpdated)
                    }
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create()
        )
    }

    @JvmStatic
    fun showUserAgentPickerDialog(fragment: BaseFragment?, onUpdated: (() -> Unit)? = null) {
        val context = fragment?.parentActivity ?: return
        val names = arrayOf(
            "Happ (по умолчанию)",
            "INCY (Инси)",
            "Karing",
            "NekoBox",
            "v2rayNG",
            "Hiddify",
            "Clash Meta",
            "exitFy"
        )
        val current = TgConfig.vpnUserAgentIndex
        val labeled = names.mapIndexed { idx, name ->
            if (idx == current) "✓ $name" else name
        }.toTypedArray()
        fragment.showDialog(
            AlertDialog.Builder(context, fragment.resourceProvider)
                .setTitle("User-Agent для подписок")
                .setItems(labeled) { _, which ->
                    TgConfig.vpnUserAgentIndex = which
                    BulletinFactory.of(fragment).createSimpleBulletin(
                        R.raw.info,
                        "User-Agent: ${TgConfig.getSelectedVpnUserAgentLabel()}"
                    ).show()
                    onUpdated?.invoke()
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create()
        )
    }

    @JvmStatic
    fun showSubInputDialog(fragment: BaseFragment?, onUpdated: (() -> Unit)? = null) {
        val context = fragment?.parentActivity ?: return
        val editText = EditTextBoldCursor(context).apply {
            setText(TgConfig.vpnSubUrl)
            setSelection(TgConfig.vpnSubUrl.length)
            hint = LocaleController.getString(R.string.DrawVpnSubUrlHint)
            setTextSize(15f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            maxLines = 5
            isSingleLine = false
            gravity = Gravity.TOP or Gravity.START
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
        val dialog = AlertDialog.Builder(context, fragment.resourceProvider)
            .setTitle(LocaleController.getString(R.string.DrawVpnSubUrl))
            .setMessage("Вставьте https:// ссылку подписки или одну/несколько строк vless://... Ключ хранится только локально на вашем телефоне.")
            .setView(container)
            .setPositiveButton("Сохранить и подключить") { _, _ ->
                val text = editText.text?.toString()?.trim().orEmpty()
                if (text.isEmpty()) {
                    clearVpnConfig(fragment, onUpdated)
                } else {
                    refreshWithProgress(fragment, text, enableAfter = true, onUpdated = onUpdated)
                }
            }
            .setNeutralButton(LocaleController.getString(R.string.DrawLocalNameReset)) { _, _ ->
                clearVpnConfig(fragment, onUpdated)
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        fragment.showDialog(dialog)
        AndroidUtilities.runOnUIThread({
            editText.requestFocus()
            AndroidUtilities.showKeyboard(editText)
        }, 120)
    }

    @JvmStatic
    fun refreshWithProgress(
        fragment: BaseFragment?,
        inputText: String,
        enableAfter: Boolean,
        onUpdated: (() -> Unit)? = null
    ) {
        val context = fragment?.parentActivity ?: return
        val progress = AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER).apply {
            setMessage("Загрузка и проверка серверов VLESS...")
            setCanCancel(true)
        }
        try {
            progress.show()
        } catch (_: Throwable) {
        }

        val isChannelInput = inputText.trim() == TgConfig.vpnFreeChannel.trim() && TgConfig.vpnSubUrl.isEmpty()
        DrawGramVpnManager.refreshSubscriptionAndPingAsync(
            inputText,
            enableAfter,
            saveAsSubUrl = !isChannelInput
        ) { ok, pinged, message ->
            try {
                if (progress.isShowing) progress.dismiss()
            } catch (_: Throwable) {
            }
            if (ok && pinged.isNotEmpty()) {
                val best = pinged.filter { it.second > 0 }.minByOrNull { it.second }
                val summary = if (best != null) {
                    "$message • Лучший: ${best.first.name} (${best.second} мс)"
                } else {
                    message
                }
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, summary).show()
            } else {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, message).show()
            }
            onUpdated?.invoke()
        }
    }

    @JvmStatic
    fun showServerPickerDialog(fragment: BaseFragment?, onUpdated: (() -> Unit)? = null) {
        val context = fragment?.parentActivity ?: return
        val nodes = DrawGramVpnManager.getCachedNodes()
        if (nodes.isEmpty()) {
            showSubInputDialog(fragment, onUpdated)
            return
        }
        val selectedIdx = TgConfig.vpnSelectedIndex
        val labels = ArrayList<String>(nodes.size + 1)
        labels.add((if (selectedIdx < 0) "✓ " else "") + LocaleController.getString(R.string.DrawVpnServerAuto))
        for (i in nodes.indices) {
            val mark = if (selectedIdx == i) "✓ " else ""
            labels.add("$mark${nodes[i].name}")
        }
        fragment.showDialog(
            AlertDialog.Builder(context, fragment.resourceProvider)
                .setTitle(LocaleController.getString(R.string.DrawVpnServer))
                .setItems(labels.toTypedArray()) { _, which ->
                    TgConfig.vpnSelectedIndex = if (which == 0) -1 else (which - 1)
                    TgConfig.vpnEnabled = true
                    onUpdated?.invoke()
                    DrawGramVpnManager.startOrRestartAsync(false) { _, msg ->
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, msg).show()
                        onUpdated?.invoke()
                    }
                }
                .setNeutralButton("Обновить пинг") { _, _ ->
                    val src = TgConfig.vpnSubUrl.ifEmpty { TgConfig.vpnFreeChannel }
                    refreshWithProgress(fragment, src, TgConfig.vpnEnabled, onUpdated)
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create()
        )
    }

    private fun clearVpnConfig(fragment: BaseFragment, onUpdated: (() -> Unit)?) {
        TgConfig.vpnEnabled = false
        TgConfig.vpnSubUrl = ""
        TgConfig.vpnNodesJson = ""
        TgConfig.vpnSelectedIndex = -1
        TgConfig.vpnLastNodeName = ""
        DrawGramVpnManager.stopAsync {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, "Ключи VPN очищены").show()
            onUpdated?.invoke()
        }
        onUpdated?.invoke()
    }
}