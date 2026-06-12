package org.example.com.susu.app

import org.example.com.susu.app.database.CarAdsTable
import org.example.com.susu.app.database.CarImagesTable
import org.example.com.susu.app.database.UsersTable
import org.example.com.susu.app.plugins.configureRouting
import org.example.com.susu.app.repository.AdsRepository
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import org.example.com.susu.app.repository.UserRepository
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

fun main() {
    Database.connect(
        url = "jdbc:postgresql://localhost:5432/car_marketplace_db",
        driver = "org.postgresql.Driver",
        user = "postgres",
        password = "1235"
    )

    transaction {
        SchemaUtils.create(UsersTable, CarAdsTable, CarImagesTable)
    }

    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }

    val adsRepository = AdsRepository()
    val userRepository = UserRepository()

    configureRouting(repository = adsRepository, userRepository = userRepository)
}