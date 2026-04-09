package org.example

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.example.model.*
import org.example.service.*
import org.example.utils.normalize
import org.telegram.telegrambots.bots.TelegramLongPollingBot
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText
import org.telegram.telegrambots.meta.api.objects.CallbackQuery
import org.telegram.telegrambots.meta.api.objects.Location
import org.telegram.telegrambots.meta.api.objects.Message
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

enum class FlowState {
    CHOOSE_CITY,
    CHOOSE_CURRENCY,
    CHOOSE_OPERATION,
    ENTER_AMOUNT,
    CHOOSE_LOCATION_OR_STATION,
    SHOW_OFFERS,
    CHOOSE_OFFERS_TO_TRACK,
}

data class UserFlow(
    var state: FlowState? = null,
    var city: String? = null,
    var currency: String? = null,
    var operation: String? = null,
    var amount: BigDecimal? = null,
    var location: Location? = null,
    var station: Station? = null,
    val selectedOffers: MutableSet<OfferKey> = mutableSetOf(),
)

data class UserSettings(
    var offersCount: Int = 5,
    var rankBy: RankBy = RankBy.RATE_TIME,
    var rublesPerSecond: Double = 1000.0 / (30 * 60),
)

data class UserContext(
    var lastSeenOffers: List<Offer> = listOf(),
    var settings: UserSettings = UserSettings(),
)

class Bot(
    token: String,
    private val username: String,
    private val domainService: DomainService,
    private val stationService: StationService,
    private val offerService: OfferService,
    private val ratesManager: RatesManager,
): TelegramLongPollingBot(token) {

    private val scope = CoroutineScope(Dispatchers.IO)
    private val flows = ConcurrentHashMap<Long, UserFlow>()
    private val contexts = ConcurrentHashMap<Long, UserContext>()

    override fun onUpdateReceived(update: Update) {
        scope.launch {
            when {
                update.hasMessage() -> handleMessage(update.message)
                update.hasCallbackQuery() -> handleCallback(update.callbackQuery)
            }
        }
    }

    private suspend fun handleMessage(message: Message) {
        val chatId = message.chatId
        val ctx = contexts.getOrPut(chatId) { UserContext() }
        val flow = flows.getOrPut(chatId) { UserFlow() }

        val text = message.text
        if (text != null && text.startsWith("/")) {
            if (text.startsWith("/restart")) {
                ratesManager.unsubscribe(chatId)
                flows.remove(chatId)
                contexts.remove(chatId)
            } else if (text.startsWith("/stop")) {
                ratesManager.unsubscribe(chatId)
            } else if (text.startsWith("/settings")) {
                sendSettingsKeyboard(chatId, ctx.settings)
            } else {
                sendText(chatId, "Отправьте команду из списка")
            }
            return
        }

        when (flow.state) {
            null -> {
                sendText(chatId, "Привет!")
                flow.state = FlowState.CHOOSE_CITY
                sendCityKeyboard(chatId)
            }
            FlowState.ENTER_AMOUNT -> {
                val amount = text.toBigDecimalOrNull()
                if (amount != null) {
                    flow.amount = amount
                    flow.state = FlowState.CHOOSE_LOCATION_OR_STATION
                    sendText(chatId, "Отправьте локацию или ближайшую станцию метро")
                } else {
                    sendText(chatId, "Введите число")
                }
            }
            FlowState.CHOOSE_LOCATION_OR_STATION -> {
                handleLocation(message)
            }
            FlowState.CHOOSE_CITY,
            FlowState.CHOOSE_CURRENCY,
            FlowState.CHOOSE_OPERATION,
            FlowState.SHOW_OFFERS -> {
                // do nothing
            }
            FlowState.CHOOSE_OFFERS_TO_TRACK -> {
                // user can update his location
                handleLocation(message)
            }
        }
    }

    private fun handleCallback(callback: CallbackQuery) {
        answerCallback(callback.id)

        val chatId = callback.message.chatId
        val ctx = contexts.getOrPut(chatId) { UserContext() }
        val flow = flows.getOrPut(chatId) { UserFlow() }

        val data = callback.data
        if (data.startsWith("settings:")) {
            if (data.startsWith("settings:count:")) {
                val value = data.substringAfter("settings:count:")
                if (value == "+") {
                    ctx.settings.offersCount++
                } else if (value == "-") {
                    ctx.settings.offersCount--
                }
            } else if (data.startsWith("settings:rankBy:")) {
                val value = data.substringAfter("settings:rankBy:")
                ctx.settings.rankBy = RankBy.valueOf(value)
                ratesManager.updateSubscription(chatId, rankBy = ctx.settings.rankBy)
            }
            updateSettingsKeyboard(
                chatId = chatId,
                messageId = callback.message.messageId,
                settings = ctx.settings,
            )
            return
        }

        when (flow.state) {
            FlowState.CHOOSE_CITY -> {
                flow.city = data.substringAfter("city:")
                flow.state = FlowState.CHOOSE_CURRENCY
                sendCurrencyKeyboard(chatId)
            }
            FlowState.CHOOSE_CURRENCY -> {
                flow.currency = data.substringAfter("currency:")
                flow.state = FlowState.CHOOSE_OPERATION
                sendOperationKeyboard(chatId)
            }
            FlowState.CHOOSE_OPERATION -> {
                flow.operation = data.substringAfter("operation:")
                flow.state = FlowState.ENTER_AMOUNT
                sendText(chatId, "Введите примерную сумму")
            }
            FlowState.CHOOSE_OFFERS_TO_TRACK -> {
                val idx = data.substringAfter("offer:").toInt()
                val ctx = contexts[chatId]!!
                val offer = ctx.lastSeenOffers[idx]
                if (offer.key() in flow.selectedOffers) {
                    flow.selectedOffers -= offer.key()
                    sendText(chatId, "Предложение ${idx+1} не будет отслеживаться")
                } else {
                    flow.selectedOffers += offer.key()
                    sendText(chatId, "Предложение ${idx+1} будет отслеживаться")
                }
            }
            null,
            FlowState.ENTER_AMOUNT,
            FlowState.CHOOSE_LOCATION_OR_STATION,
            FlowState.SHOW_OFFERS -> {
                // do nothing
            }
        }

    }

    private suspend fun handleLocation(message: Message) {
        val chatId = message.chatId
        val flow = flows[chatId]!!

        when {
            message.hasLocation() -> {
                val location = message.location
                flow.location = location
                flow.station = null
                flow.state = FlowState.SHOW_OFFERS
                showOffers(chatId)

                flow.state = FlowState.CHOOSE_OFFERS_TO_TRACK
                sendText(chatId, "Выберите какие предложения отслеживать")
            }
            message.hasText() -> {
                val stationName = normalize(message.text)
                val station = stationService.getStationByNameAndCity(name = stationName, city = flow.city!!)
                flow.station = station
                flow.location = null
                flow.state = FlowState.SHOW_OFFERS
                showOffers(chatId)

                flow.state = FlowState.CHOOSE_OFFERS_TO_TRACK
                sendText(chatId, "Выберите какие предложения отслеживать")
            }
        }
    }

    private fun sendCityKeyboard(chatId: Long) {
        val msg = SendMessage()

        val ikm = InlineKeyboardMarkup()
        ikm.keyboard = domainService.getAvailableCities()
            .map {
                listOf(
                    InlineKeyboardButton.builder()
                        .text(it.name)
                        .callbackData("city:${it.code}")
                        .build()
                )
            }

        msg.chatId = chatId.toString()
        msg.text = "Выберите город"
        msg.replyMarkup = ikm

        execute(msg)
    }

    private fun sendCurrencyKeyboard(chatId: Long) {
        val msg = SendMessage()

        val ikm = InlineKeyboardMarkup()
        ikm.keyboard = domainService.getAvailableCurrencies()
            .map {
                listOf(
                    InlineKeyboardButton.builder()
                        .text(it.name)
                        .callbackData("currency:${it.code}")
                        .build()
                )
            }

        msg.chatId = chatId.toString()
        msg.text = "Выберите валюту"
        msg.replyMarkup = ikm

        execute(msg)
    }

    private fun sendOperationKeyboard(chatId: Long) {
        val msg = SendMessage()

        val ikm = InlineKeyboardMarkup()
        ikm.keyboard = listOf(
            listOf(InlineKeyboardButton.builder()
                .text("Купить валюту")
                .callbackData("operation:sell")
                .build()),
            listOf(InlineKeyboardButton.builder()
                .text("Продать валюту")
                .callbackData("operation:buy")
                .build())
        )

        msg.chatId = chatId.toString()
        msg.text = "Выберите тип операции"
        msg.replyMarkup = ikm

        execute(msg)
    }

    private fun sendSettingsKeyboard(chatId: Long, settings: UserSettings) {
        val msg = SendMessage()
        msg.chatId = chatId.toString()
        msg.text = buildSettingsText(settings)
        msg.replyMarkup = buildSettingsMarkup(settings)

        execute(msg)
    }

    private fun updateSettingsKeyboard(chatId: Long, messageId: Int, settings: UserSettings) {
        val msg = EditMessageText.builder()
            .chatId(chatId.toString())
            .messageId(messageId)
            .text(buildSettingsText(settings))
            .replyMarkup(buildSettingsMarkup(settings))
            .build()

        execute(msg)
    }

    private fun buildSettingsText(settings: UserSettings): String {
        val sb = StringBuilder()
        sb.append("Количество предложений на странице: ${settings.offersCount}\n")
        sb.append("Сортировка предложений по: ${settings.rankBy.description()}\n")
        sb.append("Коэффициент руб/сек= ${settings.rublesPerSecond}\n")
        return sb.toString()
    }

    private fun buildSettingsMarkup(settings: UserSettings): InlineKeyboardMarkup {
        return InlineKeyboardMarkup(
            listOf(
                listOf(
                    InlineKeyboardButton.builder()
                        .text("-")
                        .callbackData("settings:count:-")
                        .build(),
                    InlineKeyboardButton.builder()
                        .text("+")
                        .callbackData("settings:count:+")
                        .build()
                ),
            ) + RankBy.entries.map {
                val text = it.description() + if (it == settings.rankBy) " ✅" else ""
                listOf(
                    InlineKeyboardButton.builder()
                        .text(text)
                        .callbackData("settings:rankBy:${it.name}")
                        .build()
                )
            }
        )
    }

    private fun RankBy.description(): String {
        return when (this) {
            RankBy.RATE -> "По курсу"
            RankBy.DISTANCE -> "По расстоянию"
            RankBy.TIME -> "По времени (на метро)"
            RankBy.RATE_TIME -> "По курсу и времени (на метро)"
        }
    }

    private suspend fun showOffers(chatId: Long) {
        val flow = flows[chatId]!!
        val ctx = contexts[chatId]!!

        val city = domainService.getCityByCode(flow.city!!)!!
        val currency = domainService.getCurrencyByCode(flow.currency!!)!!
        val operation = Operation.get(flow.operation!!)!!
        val coords = flow.location?.let { Coords(lat = it.latitude, lon = it.longitude) }

        val offers = offerService.getOffers(
            city = city,
            currency = currency,
            operation = operation,
            amount = flow.amount!!,
            coords = coords,
            station = flow.station,
            rankBy = ctx.settings.rankBy,
            coef = ctx.settings.rublesPerSecond,
        )

        val finalOffers = offerService.getTopOffersIncluding(
            offers = offers,
            offersToInclude = flow.selectedOffers,
            offersCount = ctx.settings.offersCount
        )
        println("Final offers: $finalOffers")
        println("Selected offers: ${flow.selectedOffers}")

        ctx.lastSeenOffers = finalOffers

        sendOffersKeyboard(chatId, finalOffers, flow.selectedOffers)

        ratesManager.subscribe(
            chatId = chatId,
            city = city,
            currency = currency,
            operation = operation,
            amount = flow.amount!!,
            coords = coords,
            station = flow.station,
            rankBy = ctx.settings.rankBy,
            coef = ctx.settings.rublesPerSecond,
            callback = { offers ->
                val finalOffers = offerService.getTopOffersIncluding(
                    offers = offers,
                    offersToInclude = flow.selectedOffers,
                    offersCount = ctx.settings.offersCount
                )
                if (!(finalOffers equalsIgnoringRefreshDate ctx.lastSeenOffers)) {
                    println("Обновилось!")
                    ctx.lastSeenOffers = finalOffers
                    sendOffersKeyboard(chatId, finalOffers, flow.selectedOffers)
                }
            }
        )
    }

    private fun sendOffersKeyboard(chatId: Long, offers: List<Offer>, selectedOffers: Set<OfferKey>) {
        val msg = SendMessage()
        msg.chatId = chatId.toString()
        msg.text = buildOffersText(offers)
        msg.replyMarkup = buildOffersMarkup(offers, selectedOffers)

        execute(msg)
    }

    private fun buildOffersText(offers: List<Offer>): String {
        val sb = StringBuilder()
        offers.forEachIndexed { index, offer ->
            val distInfo = getDistInfo(offer.distance)
            val timeInfo = getTimeInfo(offer.time)
            val metroTimeInfo = offer.metroTime?.let {
                getMetroTimeInfo(it)
            }

            sb.append("${index+1}. ${offer.bankName} - ${offer.officeName}\n")
            sb.append("   Метро: ${offer.station}\n")
            sb.append("   Банк покупает за: ${offer.buy}\n")
            sb.append("   Банк продает за: ${offer.sell}\n")
            sb.append("   Время обновления: ${formatInstant(offer.refreshDate)}\n")
            sb.append(distInfo)
            sb.append(timeInfo)
            metroTimeInfo?.let {sb.append(it)}
            sb.append("   https://yandex.ru/maps/?ll=${offer.lon},${offer.lat}&z=18&l=map\n")
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun getDistInfo(dist: Double): String {
        val distStr = if (dist < 1000) {
            "${dist.toInt()} м"
        } else {
            val km = dist / 1000
            "%.2f".format(km).trimEnd('0').trimEnd(',') + " км"
        }
        return "   Расстояние: $distStr\n"
    }

    private fun getTimeInfo(time: Double): String {
        val totalMinutes = (time / 60).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60

        val timeStr = when {
            hours > 0 && minutes > 0 -> "${hours} ч ${minutes} мин"
            hours > 0 -> "${hours} ч"
            else -> "${minutes} мин"
        }
        return "   Время: $timeStr\n"
    }

    private fun getMetroTimeInfo(metroTime: Int): String {
        val totalMinutes = (metroTime.toDouble() / 60).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60

        val timeStr = when {
            hours > 0 && minutes > 0 -> "${hours} ч ${minutes} мин"
            hours > 0 -> "${hours} ч"
            else -> "${minutes} мин"
        }
        return "   Время на метро: $timeStr\n"
    }

    private fun formatInstant(instant: Instant): String {
        val zone = ZoneId.systemDefault()

        val zdt = instant.atZone(zone)
        val now = ZonedDateTime.now(zone)

        return if (zdt.toLocalDate() == now.toLocalDate()) {
            zdt.format(DateTimeFormatter.ofPattern("HH:mm"))
        } else {
            zdt.format(DateTimeFormatter.ofPattern("HH:mm (dd.MM.yyyy)"))
        }
    }

    private fun buildOffersMarkup(offers: List<Offer>, selectedOffers: Set<OfferKey>): InlineKeyboardMarkup {
        return InlineKeyboardMarkup(
            offers.mapIndexed { index, offer ->
                val text = if (offer.key() in selectedOffers) "${index + 1} ✅" else "${index + 1}"
                listOf(
                    InlineKeyboardButton.builder()
                        .text(text)
                        .callbackData("offer:$index")
                        .build()
                )
            }
        )
    }

    private fun answerCallback(callbackId: String) {
        val answer = AnswerCallbackQuery()
        answer.callbackQueryId = callbackId
        execute(answer)
    }

    private fun sendText(chatId: Long, text: String) {
        val msg = SendMessage()
        msg.chatId = chatId.toString()
        msg.text = text
        execute(msg)
    }

    override fun getBotUsername() = username

}