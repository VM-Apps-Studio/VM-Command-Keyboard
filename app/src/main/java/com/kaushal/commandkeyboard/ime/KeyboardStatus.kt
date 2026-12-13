package com.kaushal.commandkeyboard.ime

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

object KeyboardStatus {
    private fun id(ctx: Context) = ComponentName(ctx, CommandKeyboardService::class.java)

    fun isEnabled(ctx: Context): Boolean {
        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val me = id(ctx)
        return imm.enabledInputMethodList.any { it.component == me }
    }

    fun isCurrent(ctx: Context): Boolean {
        val current = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        return ComponentName.unflattenFromString(current) == id(ctx)
    }
}
