package com.exteragram.messenger.preferences

import android.content.Context
import android.widget.EditText
import android.widget.FrameLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.AlertDialog

object DrawGramLocalUi {
    @JvmStatic
    fun showInput(
        context: Context,
        title: String,
        subtitle: String,
        current: String,
        onSave: (String) -> Unit
    ) {
        val input = EditText(context).apply {
            setText(current)
            setSingleLine(true)
            setSelection(current.length)
        }
        val wrap = FrameLayout(context).apply {
            val pad = AndroidUtilities.dp(20f)
            setPadding(pad, AndroidUtilities.dp(6f), pad, 0)
            addView(input)
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(subtitle)
            .setView(wrap)
            .setPositiveButton("Сохранить") { _, _ ->
                onSave(input.text.toString().trim())
            }
            .setNeutralButton("Сбросить") { _, _ ->
                onSave("")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    @JvmStatic
    fun showStarsDialog(context: Context, onChanged: Runnable? = null) {
        val cur = if (TgConfig.localStarsBalance < 0L) "" else TgConfig.localStarsBalance.toString()
        showInput(context, "Локальный баланс Stars", "Только для этого устройства (пусто = реальный)", cur) { v ->
            TgConfig.localStarsBalance = v.toLongOrNull() ?: -1L
            onChanged?.run()
        }
    }

    @JvmStatic
    fun showGramDialog(context: Context, onChanged: Runnable? = null) {
        showInput(context, "Локальный баланс Gram / TON", "Только для этого устройства (пусто = реальный)", TgConfig.localGramBalance) { v ->
            TgConfig.localGramBalance = v
            onChanged?.run()
        }
    }

    @JvmStatic
    fun showPhoneDialog(context: Context, onChanged: Runnable? = null) {
        showInput(context, "Локальный номер телефона", "Меняет отображение только в этом клиенте (пусто = реальный)", TgConfig.localPhoneNumber) { v ->
            TgConfig.localPhoneNumber = v
            onChanged?.run()
        }
    }

    @JvmStatic
    fun showLocalPurchaseDialog(context: Context, onConfirm: Runnable? = null) {
        AlertDialog.Builder(context)
            .setTitle("Локальное действие")
            .setMessage("Применить локально (только визуально на этом устройстве)?")
            .setPositiveButton("Применить локально") { _, _ ->
                TgConfig.localNftBgEnabled = true
                onConfirm?.run()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }
}