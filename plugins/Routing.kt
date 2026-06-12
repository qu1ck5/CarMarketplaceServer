package org.example.com.susu.app.plugins

import org.jetbrains.exposed.sql.transactions.transaction
import io.ktor.http.content.*
import io.ktor.server.request.*
import java.io.File
import java.util.UUID
import org.example.com.susu.app.repository.AdsRepository
import org.example.com.susu.app.repository.UserRepository
import org.example.com.susu.app.repository.UserRegisterDto
import org.example.com.susu.app.repository.UserLoginDto
import org.example.com.susu.app.repository.AuthResponseDto
import org.example.com.susu.app.repository.UserResponseDto
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.http.content.staticFiles
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.com.susu.app.database.CarAdsTable
import org.example.com.susu.app.database.CarImagesTable
import org.example.com.susu.app.database.UsersTable
import org.example.com.susu.app.repository.BlockUserRequest
import org.example.com.susu.app.repository.UpdateAdRequest
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq

fun Application.configureRouting(repository: AdsRepository, userRepository: UserRepository) {
    routing {

        staticFiles("/uploads", java.io.File("uploads"))

        route("/api/ads") {

            get("/{id}") {
                val idParam = call.parameters["id"]?.toIntOrNull()
                if (idParam == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Некорректный ID объявления"))
                    return@get
                }

                val adDetail = repository.fetchAdDetailFromDB(idParam)

                if (adDetail != null) {
                    call.respond(HttpStatusCode.OK, adDetail)
                } else {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to "Объявление не найдено"))
                }
            }

            get {
                val brand = call.request.queryParameters["brand"]
                val price = call.request.queryParameters["price"]?.toIntOrNull()

                val ads = repository.fetchAdsFromDB(brand, price)
                call.respond(ads)
            }

            post {
                try {
                    val adDto = call.receive<org.example.com.susu.app.repository.CarAdDto>()
                    val newId = repository.saveAdToDB(adDto)
                    call.respond(HttpStatusCode.Created, mapOf("id" to newId))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.BadRequest, "Ошибка данных: ${e.localizedMessage}")
                }
            }

            post("/upload") {
                try {
                    val multipart = call.receiveMultipart()
                    var fileName = ""

                    multipart.forEachPart { part ->
                        if (part is PartData.FileItem) {
                            val fileExtension = File(part.originalFileName ?: "photo.jpg").extension
                            fileName = "${UUID.randomUUID()}.$fileExtension"

                            val uploadDir = File("uploads")
                            if (!uploadDir.exists()) uploadDir.mkdirs()

                            val file = File(uploadDir, fileName)
                            part.streamProvider().use { input ->
                                file.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                        part.dispose()
                    }

                    if (fileName.isNotEmpty()) {
                        val fileUrl = "https://carmarket-susu.loca.lt/uploads/$fileName"
                        call.respond(HttpStatusCode.OK, mapOf("url" to fileUrl))
                    } else {
                        call.respond(HttpStatusCode.BadRequest, "Файл не найден в запросе")
                    }
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, "Ошибка сервера: ${e.localizedMessage}")
                }
            }

            delete("/{id}") {
                val adId = call.parameters["id"]?.toIntOrNull()
                val userId = call.request.queryParameters["userId"]?.toIntOrNull()

                if (adId == null || userId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Некорректные параметры"))
                    return@delete
                }

                val userRole = transaction {
                    UsersTable.select { UsersTable.id eq userId }
                        .singleOrNull()?.get(UsersTable.role) ?: "user"
                }

                val adsRepository = AdsRepository()

                val success = if (userRole.toString().trim().equals("admin", ignoreCase = true)) {
                    transaction {
                        CarImagesTable.deleteWhere { CarImagesTable.carAdId eq adId }
                        CarAdsTable.deleteWhere { CarAdsTable.id eq adId } > 0
                    }
                } else {
                    adsRepository.deleteAdFromDB(adId, userId)
                }

                if (success) {
                    call.respond(HttpStatusCode.OK, mapOf("status" to "Успешно удалено"))
                } else {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Нет прав на удаление"))
                }
            }

            put("/{id}") {
                val adId = call.parameters["id"]?.toIntOrNull()
                val request = call.receive<UpdateAdRequest>()

                if (adId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Некорректный ID"))
                    return@put
                }

                val adsRepository = AdsRepository()
                val success = adsRepository.updateAdInDB(adId, request)

                if (success) {
                    call.respond(HttpStatusCode.OK, mapOf("status" to "Объявление полностью обновлено"))
                } else {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Ошибка изменения данных или нет прав"))
                }
            }
        }

        route("/api/auth") {

            post("/register") {
                try {
                    val registerData = call.receive<UserRegisterDto>()

                    val isSuccess = transaction {
                        userRepository.registerUser(registerData)
                    }

                    if (isSuccess) {
                        call.respond(HttpStatusCode.Created, "")
                    } else {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Username already taken"))
                    }
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to e.localizedMessage))
                }
            }

            post("/login") {
                val loginRequest = call.receive<UserLoginDto>()

                val userRow = transaction {
                    UsersTable.select { UsersTable.username eq loginRequest.username }
                        .singleOrNull()
                }

                if (userRow != null) {
                    val dbPassword = userRow[UsersTable.password].toString()

                    // ИСПРАВЛЕНО: Безопасное чтение булевой колонки runs smoothly
                    val isBlocked = userRow.getOrNull(UsersTable.isBlocked) ?: false

                    if (isBlocked) {
                        call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Ваш аккаунт заблокирован!"))
                        return@post
                    }

                    if (dbPassword == loginRequest.password) {
                        val userIdInt = userRow[UsersTable.id].toString().toIntOrNull() ?: 0

                        call.respond(
                            HttpStatusCode.OK,
                            UserResponseDto(
                                id = userIdInt,
                                username = userRow[UsersTable.username],
                                email = userRow[UsersTable.email],
                                role = userRow[UsersTable.role].toString(),
                                isBlocked = isBlocked
                            )
                        )
                    } else {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Неверный пароль"))
                    }
                } else {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Пользователь не найден"))
                }
            }
        }

        route("/api/admin") {

            get("/users") {
                val adminId = call.request.queryParameters["adminId"]?.toIntOrNull()

                if (adminId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Не указан adminId"))
                    return@get
                }

                val userRole = transaction {
                    UsersTable.select { UsersTable.id eq adminId }
                        .singleOrNull()?.get(UsersTable.role) ?: "user"
                }

                if (!userRole.toString().trim().equals("admin", ignoreCase = true)) {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Доступ запрещен"))
                    return@get
                }

                val users = userRepository.getAllUsersFromDB(adminId)
                call.respond(HttpStatusCode.OK, users)
            }

            post("/block") {
                val request = call.receive<BlockUserRequest>()

                val adminRole = transaction {
                    UsersTable.select { UsersTable.id eq request.adminId }
                        .singleOrNull()?.get(UsersTable.role) ?: "user"
                }

                if (!adminRole.toString().trim().equals("admin", ignoreCase = true)) {
                    call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Доступ запрещен"))
                    return@post
                }

                val success = userRepository.updateUserBlockStatusInDB(request.targetUserId, request.block)

                if (success) {
                    val message = if (request.block) "Пользователь заблокирован" else "Пользователь разблокирован"
                    call.respond(HttpStatusCode.OK, mapOf("status" to message))
                } else {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Не удалось обновить статус"))
                }
            }
        }
    }
}