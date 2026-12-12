package com.aiphone.launcher.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import com.aiphone.launcher.brain.Card
import com.aiphone.launcher.brain.ConfirmRequest
import com.aiphone.launcher.brain.Contact
import com.aiphone.launcher.brain.InboxMessage
import com.aiphone.launcher.brain.PhoneActions

/** The screen side: shows cards and asks the person to approve risky steps. */
interface AssistantUi {
    fun show(card: Card)
    suspend fun confirm(request: ConfirmRequest): Boolean
}

/** Does the real work on the phone using standard Android features. */
class AndroidPhoneActions(
    private val context: Context,
    private val ui: AssistantUi,
) : PhoneActions {

    override fun findContacts(name: String): List<Contact> {
        if (name.isBlank()) return emptyList()
        val found = mutableListOf<Contact>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL,
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%${name.trim()}%"),
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
        )?.use { c ->
            while (c.moveToNext() && found.size < 8) {
                val number = c.getString(1) ?: continue
                val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources, c.getInt(2), c.getString(3)
                ).toString()
                val contact = Contact(c.getString(0) ?: number, number, label)
                if (found.none { digits(it.number) == digits(number) }) found += contact
            }
        }
        return found
    }

    override fun placeCall(number: String) {
        start(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)))
    }

    override fun sendSms(number: String, text: String) {
        val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION") SmsManager.getDefault()
        }
        val parts = sms.divideMessage(text)
        sms.sendMultipartTextMessage(number, null, parts, null, null)
    }

    override fun sendWhatsApp(contact: Contact, text: String): String {
        // Best case: reply straight from a recent WhatsApp notification, with no screen needed.
        if (NotificationReader.reply(context, contact.name, text)) {
            return "WhatsApp reply sent to ${contact.name}."
        }
        // Otherwise open the chat with the message typed in; the person taps send in WhatsApp.
        var number = digits(contact.number)
        if (number.startsWith("0")) number = "44" + number.drop(1) // Prototype assumes UK numbers.
        start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")))
        return "Opened WhatsApp with the message ready. The person needs to tap send in WhatsApp."
    }

    override fun recentMessages(fromName: String, limit: Int): List<InboxMessage> {
        val all = smsInbox(limit * 4) + NotificationReader.recent()
        return all
            .filter { fromName.isBlank() || it.sender.contains(fromName.trim(), ignoreCase = true) }
            .sortedByDescending { it.timeMillis }
            .take(limit)
    }

    private fun smsInbox(max: Int): List<InboxMessage> {
        val out = mutableListOf<InboxMessage>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null, null,
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < max) {
                val address = c.getString(0) ?: continue
                out += InboxMessage(nameForNumber(address), c.getString(1).orEmpty(), "SMS", c.getLong(2))
            }
        }
        return out
    }

    private fun nameForNumber(number: String): String {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) return c.getString(0) ?: number }
        return number
    }

    override fun setAlarm(hour: Int, minute: Int, label: String) {
        start(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        )
    }

    override fun setTimer(seconds: Int, label: String) {
        start(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        )
    }

    override fun openApp(appName: String): Boolean {
        val pm = context.packageManager
        val launchable = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).filter { it.activityInfo.packageName != context.packageName }
        val wanted = appName.trim().lowercase()
        val match = launchable.firstOrNull { it.loadLabel(pm).toString().lowercase() == wanted }
            ?: launchable.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(wanted) }
            ?: return false
        val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        start(intent)
        return true
    }

    override fun showDirections(destination: String) {
        start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(destination)}")))
    }

    override fun show(card: Card) = ui.show(card)

    override suspend fun confirm(request: ConfirmRequest): Boolean = ui.confirm(request)

    private fun start(intent: Intent) {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun digits(s: String) = s.filter { it.isDigit() }
}
