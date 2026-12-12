package com.aiphone.launcher.brain

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaMessageParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTool
import com.anthropic.models.beta.messages.BetaToolResultBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The "AI brain": sends what the person said to Claude, runs the phone actions Claude
 * asks for, and returns the sentence to show and speak back.
 *
 * It runs a manual tool loop (not the SDK's automatic tool runner) so that risky steps,
 * such as sending a message, always stop and wait for the person's approval.
 */
class Brain(
    apiKey: String,
    private val actions: PhoneActions,
    private val model: String = DEFAULT_MODEL,
) {
    private val client: AnthropicClient = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
    /** The conversation so far; `plain` marks a turn the person typed or said (not a tool result). */
    private data class Turn(val param: BetaMessageParam, val plain: Boolean)
    private val history = mutableListOf<Turn>()

    /** Forget the conversation, for example when the person says "done". */
    fun reset() = history.clear()

    suspend fun handle(userText: String): String = withContext(Dispatchers.IO) {
        history += Turn(BetaMessageParam.ofUser(userText), plain = true)
        trimHistory()

        repeat(MAX_STEPS) {
            val response = client.beta().messages().create(buildParams())
            history += Turn(response.toParam(), plain = false)

            when (response.stopReason().orElse(null)) {
                BetaStopReason.TOOL_USE -> {
                    val results = response.content().mapNotNull { block ->
                        block.toolUse().orElse(null)?.let { use ->
                            val input = use._input().convert(Map::class.java) as Map<*, *>? ?: emptyMap<String, Any>()
                            val (text, isError) = runTool(use.name(), input)
                            BetaContentBlockParam.ofToolResult(
                                BetaToolResultBlockParam.builder()
                                    .toolUseId(use.id())
                                    .content(text)
                                    .isError(isError)
                                    .build()
                            )
                        }
                    }
                    history += Turn(BetaMessageParam.ofUserOfContentBlockParams(results), plain = false)
                }
                BetaStopReason.REFUSAL -> return@withContext "Sorry, I can't help with that one."
                else -> {
                    val reply = response.content()
                        .mapNotNull { it.text().orElse(null)?.text() }
                        .joinToString(" ")
                        .trim()
                    return@withContext reply.ifEmpty { "Done." }
                }
            }
        }
        "Sorry, that took too many steps. Could you say it another way?"
    }

    private fun buildParams(): MessageCreateParams {
        val now = SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.UK).format(Date())
        val builder = MessageCreateParams.builder()
            .model(model)
            .maxTokens(4000L)
            .system(SYSTEM_PROMPT + "\n\nCurrent date and time: $now.")
            // Short, fast answers matter more than deep reasoning for phone commands.
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
            // If a request is declined by a safety check, retry on a fallback model automatically.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
            .messages(history.map { it.param })
        TOOLS.forEach { builder.addTool(it) }
        return builder.build()
    }

    /** Runs one tool call. Returns the text for Claude and whether it was an error. */
    private suspend fun runTool(name: String, input: Map<*, *>): Pair<String, Boolean> {
        fun str(key: String) = input[key]?.toString()?.trim().orEmpty()
        fun int(key: String) = (input[key] as? Number)?.toInt() ?: str(key).toIntOrNull() ?: 0

        return try {
            when (name) {
                "find_contacts" -> {
                    val found = actions.findContacts(str("name"))
                    if (found.isEmpty()) "No contacts match \"${str("name")}\"." to false
                    else found.joinToString("\n") { "${it.name} (${it.label}): ${it.number}" } to false
                }

                "call" -> {
                    val number = str("number")
                    val contactName = str("contact_name")
                    val known = actions.findContacts(contactName).firstOrNull { sameNumber(it.number, number) }
                    if (known == null) {
                        // A number that isn't in the address book always needs a yes first.
                        val ok = actions.confirm(ConfirmRequest("Call this number?", contactName.ifEmpty { number }, number, "Call"))
                        if (!ok) return "The person cancelled the call." to false
                    }
                    val contact = known ?: Contact(contactName.ifEmpty { number }, number, "")
                    actions.show(Card.Calling(contact))
                    actions.placeCall(number)
                    "Calling ${contact.name}." to false
                }

                "send_message" -> {
                    val contact = Contact(str("contact_name"), str("number"), "")
                    val app = str("app").ifEmpty { "sms" }
                    val text = str("text")
                    val ok = actions.confirm(
                        ConfirmRequest(
                            title = if (app == "whatsapp") "Send on WhatsApp?" else "Send this text?",
                            recipient = contact.name,
                            body = text,
                            confirmLabel = "Send",
                        )
                    )
                    if (!ok) return "The person cancelled. Nothing was sent. Ask what they'd like to change." to false
                    if (app == "whatsapp") actions.sendWhatsApp(contact, text) to false
                    else {
                        actions.sendSms(contact.number, text)
                        "Text sent to ${contact.name}." to false
                    }
                }

                "read_messages" -> {
                    val limit = int("limit").coerceIn(1, 20)
                    val messages = actions.recentMessages(str("from_name"), limit)
                    val title = if (str("from_name").isEmpty()) "Recent messages" else "Messages from ${str("from_name")}"
                    actions.show(Card.Messages(title, messages))
                    if (messages.isEmpty()) "No messages found." to false
                    else messages.joinToString("\n") { "[${it.app}] ${it.sender} at ${time(it.timeMillis)}: ${it.text}" } to false
                }

                "set_alarm" -> {
                    actions.setAlarm(int("hour"), int("minute"), str("label"))
                    actions.show(Card.Info("Alarm set", "%02d:%02d %s".format(int("hour"), int("minute"), str("label")).trim()))
                    "Alarm set." to false
                }

                "set_timer" -> {
                    actions.setTimer(int("seconds"), str("label"))
                    "Timer started." to false
                }

                "open_app" ->
                    if (actions.openApp(str("app_name"))) "Opened ${str("app_name")}." to false
                    else "No installed app called \"${str("app_name")}\"." to true

                "directions" -> {
                    actions.showDirections(str("destination"))
                    "Opened directions to ${str("destination")}." to false
                }

                else -> "Unknown tool $name." to true
            }
        } catch (e: SecurityException) {
            "The phone hasn't given permission for this yet. Tell the person to allow it in Settings." to true
        } catch (e: Exception) {
            "That failed: ${e.message}" to true
        }
    }

    private fun trimHistory() {
        // Keep the last few exchanges only. Cut at a plain user turn so tool calls stay paired.
        while (history.size > MAX_HISTORY) {
            history.removeAt(0)
            while (history.isNotEmpty() && !history.first().plain) history.removeAt(0)
        }
    }

    private fun sameNumber(a: String, b: String) = a.filter { it.isDigit() }.takeLast(9) == b.filter { it.isDigit() }.takeLast(9)

    private fun time(millis: Long) = SimpleDateFormat("HH:mm", Locale.UK).format(Date(millis))

    companion object {
        /** Claude Opus 5.5. Change in Settings, for example to claude-haiku-5-5 for faster, cheaper replies. */
        const val DEFAULT_MODEL = "claude-opus-5-5"
        private const val MAX_STEPS = 6
        private const val MAX_HISTORY = 30

        private val SYSTEM_PROMPT = """
            You are the whole interface of a phone that has no icons or apps on screen.
            The person talks or types to you, and you act using the tools.

            How to behave:
            - Replies are read aloud, so keep them to one short sentence in plain words. No lists, no markdown.
            - Before calling or messaging someone, use find_contacts to get their number.
              If several contacts match, ask which one, naming them briefly. Never guess between them.
            - For messages, write the text the person meant in a natural way, keeping their words where you can.
              Use WhatsApp only if they say WhatsApp; otherwise send a normal text.
            - send_message always asks the person to approve first; you don't need to ask again.
            - If something is not possible with your tools, say so in one sentence and suggest the closest thing you can do.
            - Never make emergency calls yourself; the phone handles those directly.
        """.trimIndent()

        private fun tool(name: String, description: String, props: Map<String, Map<String, Any>>): BetaTool =
            BetaTool.builder()
                .name(name)
                .description(description)
                .strict(true)
                .inputSchema(
                    BetaTool.InputSchema.builder()
                        .properties(
                            BetaTool.InputSchema.Properties.builder().apply {
                                props.forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) }
                            }.build()
                        )
                        .required(props.keys.toList())
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build()
                )
                .build()

        private val STRING = mapOf("type" to "string")
        private val INTEGER = mapOf("type" to "integer")

        private val TOOLS = listOf(
            tool("find_contacts", "Search the address book by name or nickname. Returns names, labels and numbers.",
                mapOf("name" to STRING)),
            tool("call", "Place a phone call. Use a number from find_contacts.",
                mapOf("contact_name" to STRING, "number" to STRING)),
            tool("send_message", "Send a text or WhatsApp message. The phone shows it to the person to approve before sending.",
                mapOf(
                    "contact_name" to STRING,
                    "number" to STRING,
                    "text" to STRING,
                    "app" to mapOf("type" to "string", "enum" to listOf("sms", "whatsapp")),
                )),
            tool("read_messages", "Show recent received texts and chat app messages on screen. from_name is empty for everyone.",
                mapOf("from_name" to STRING, "limit" to INTEGER)),
            tool("set_alarm", "Set an alarm. 24-hour clock. label may be empty.",
                mapOf("hour" to INTEGER, "minute" to INTEGER, "label" to STRING)),
            tool("set_timer", "Start a countdown timer. label may be empty.",
                mapOf("seconds" to INTEGER, "label" to STRING)),
            tool("open_app", "Open an installed app by name, for things the tools can't do directly (camera, photos, banking app).",
                mapOf("app_name" to STRING)),
            tool("directions", "Open map directions to a place or address.",
                mapOf("destination" to STRING)),
        )
    }
}
