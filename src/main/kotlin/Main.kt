package org.example

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.config.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.json.Json
import org.example.db.PostgresDomainRepository
import org.example.db.PostgresStationRepository
import org.example.model.yandexmetro.SchemaDto
import org.example.service.*
import org.jetbrains.exposed.v1.jdbc.Database
import org.telegram.telegrambots.meta.TelegramBotsApi
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession

fun main(args: Array<String>) {
    EngineMain.main(args)
}

suspend fun Application.module() {
    configureDb()

    val domainRepository = PostgresDomainRepository()
    val domainService = DomainService(domainRepository = domainRepository)
    try {
        domainService.init()
        println("Все ок")
        println("Города: ${domainService.getAvailableCities().map { it.name }}")
        println("Валюты: ${domainService.getAvailableCurrencies().map { it.name }}")
    } catch (e: Exception) {
        println("Не ок(")
        println(e.message)
    }

    val stationRepository = PostgresStationRepository()
    val stationService = StationService(stationRepository = stationRepository)

    val bankiService = BankiService()

    val offerRanker = OfferRanker(stationService = stationService)

    val offerService = OfferService(
        bankiService = bankiService,
        offerRanker = offerRanker,
    )

    val ratesManager = RatesManager(
        bankiService = bankiService,
        offerRanker = offerRanker,
    )
    ratesManager.start()

    startBot(
        config = environment.config,
        domainService = domainService,
        stationService = stationService,
        offerService = offerService,
        ratesManager = ratesManager
    )

    configureRouting(stationService = stationService)
}

fun Application.configureRouting(stationService: StationService) {
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
        })
    }
    routing {
        route("/admin") {
            route("/ff") {
                get("/updateEnabled") {
                    call.respond(mapOf("enabled" to FeatureFlags.updateEnabled.get()))
                }
                post("/updateEnabled") {
                    val enabled = call.request.queryParameters["enabled"]?.toBooleanStrictOrNull()

                    if (enabled == null) {
                        call.respond(HttpStatusCode.BadRequest, "enabled must be true or false")
                        return@post
                    }

                    FeatureFlags.updateEnabled.set(enabled)
                    call.respond(mapOf("enabled" to enabled))
                }
            }

            post("/loadSchema/{city}") {
                try {
                    val city = call.parameters["city"]!!
                    val schema = call.receive<SchemaDto>()

                    stationService.saveSchema(schema, city)

                    call.respond(HttpStatusCode.NoContent)
                } catch (ex: Exception) {
                    println(ex.message)
                    call.respond(HttpStatusCode.InternalServerError)
                }
            }
        }
    }
}

fun Application.configureDb() {
    val config = environment.config
    val dbHost = System.getenv("DB_HOST") ?: "localhost"
    val dbPort = System.getenv("DB_PORT") ?: "5432"
    val dbName = System.getenv("DB_NAME") ?: "exchange_bot_db"
    val url = "jdbc:postgresql://$dbHost:$dbPort/$dbName"
    val user = config.property("storage.user").getString()
    val password = config.property("storage.password").getString()

//    println(url)

    Database.connect(
        url = url,
        user = user,
        password = password
    )
}

fun startBot(
    config: ApplicationConfig,
    domainService: DomainService,
    stationService: StationService,
    offerService: OfferService,
    ratesManager: RatesManager
) {
    val api = TelegramBotsApi(DefaultBotSession::class.java)

    val bot = Bot(
        token = config.property("bot.token").getString(),
        username = config.property("bot.username").getString(),
        domainService = domainService,
        stationService = stationService,
        offerService = offerService,
        ratesManager = ratesManager,
    )

    api.registerBot(bot)
}