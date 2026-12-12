package com.aiphone.launcher.brain

/** A person from the phone's address book. */
data class Contact(val name: String, val number: String, val label: String)

/** One received message (SMS or a chat app notification). */
data class InboxMessage(
    val sender: String,
    val text: String,
    val app: String,
    val timeMillis: Long,
)

/** Something the assistant wants to show on screen for a moment. */
sealed interface Card {
    data class Calling(val contact: Contact) : Card
    data class Messages(val title: String, val messages: List<InboxMessage>) : Card
    data class Info(val title: String, val detail: String) : Card
}

/** A risky step that the person must approve before it happens. */
data class ConfirmRequest(
    val title: String,
    val recipient: String,
    val body: String,
    val confirmLabel: String,
)

/**
 * Everything the AI brain is allowed to do on the phone.
 * The Android implementation lives in actions/AndroidPhoneActions.kt;
 * keeping this interface free of Android types makes the brain testable on a normal JVM.
 */
interface PhoneActions {
    fun findContacts(name: String): List<Contact>
    fun placeCall(number: String)
    fun sendSms(number: String, text: String)
    /** Returns a short status line describing what happened. */
    fun sendWhatsApp(contact: Contact, text: String): String
    fun recentMessages(fromName: String, limit: Int): List<InboxMessage>
    fun setAlarm(hour: Int, minute: Int, label: String)
    fun setTimer(seconds: Int, label: String)
    /** Returns false when no installed app matches. */
    fun openApp(appName: String): Boolean
    fun showDirections(destination: String)

    /** Shows a card on screen. */
    fun show(card: Card)

    /** Shows a confirmation card and waits until the person says or taps yes or no. */
    suspend fun confirm(request: ConfirmRequest): Boolean
}
