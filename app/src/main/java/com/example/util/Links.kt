package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Single place to manage all social links, handles, and the WhatsApp phone number
 * shown on the About ("Haqida") screen.
 *
 * Replace [WHATSAPP_PHONE_NUMBER] with digits including country code (no "+" or spaces),
 * e.g. "998901234567".
 */
object Links {
    const val INSTAGRAM_HANDLE = "@itsabu_28"
    const val INSTAGRAM_USERNAME = "itsabu_28"
    const val INSTAGRAM_DEEP_LINK = "instagram://user?username=$INSTAGRAM_USERNAME"
    const val INSTAGRAM_WEB_URL = "https://www.instagram.com/itsabu_28?avpt=eGhha3AxYXV4Y29n"

    const val TELEGRAM_PROFILE_HANDLE = "@itsabu"
    const val TELEGRAM_PROFILE_DOMAIN = "itsabu"
    const val TELEGRAM_PROFILE_DEEP_LINK = "tg://resolve?domain=$TELEGRAM_PROFILE_DOMAIN"
    const val TELEGRAM_PROFILE_WEB_URL = "https://t.me/$TELEGRAM_PROFILE_DOMAIN"

    const val TELEGRAM_CHANNEL_HANDLE = "@techweblab"
    const val TELEGRAM_CHANNEL_DOMAIN = "techweblab"
    const val TELEGRAM_CHANNEL_DEEP_LINK = "tg://resolve?domain=$TELEGRAM_CHANNEL_DOMAIN"
    const val TELEGRAM_CHANNEL_WEB_URL = "https://t.me/$TELEGRAM_CHANNEL_DOMAIN"

    const val WHATSAPP_HANDLE = "@itsabu28"
    const val WHATSAPP_PHONE_NUMBER = "PHONE_NUMBER"
    const val WHATSAPP_DEEP_LINK = "whatsapp://send?phone=$WHATSAPP_PHONE_NUMBER"
    const val WHATSAPP_WEB_URL = "https://wa.me/$WHATSAPP_PHONE_NUMBER"

    /**
     * Tries the native app deep link first via [Intent.resolveActivity], then falls back
     * to opening [webUrl] in a browser. Returns `true` if an activity handled the intent,
     * or `false` if no app or browser could open the link.
     */
    fun openWithFallback(
        context: Context,
        deepLinkUrl: String?,
        webUrl: String,
    ): Boolean {
        val pm = context.packageManager

        if (!deepLinkUrl.isNullOrBlank()) {
            val deepIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLinkUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (deepIntent.resolveActivity(pm) != null) {
                val launched = runCatching {
                    context.startActivity(deepIntent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }

        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (webIntent.resolveActivity(pm) != null) {
            return runCatching {
                context.startActivity(webIntent)
                true
            }.getOrDefault(false)
        }

        return false
    }
}
