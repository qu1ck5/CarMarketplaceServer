package org.example.com.susu.app.repository

import org.example.com.susu.app.database.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDateTime

@Serializable
data class CarAdDto(
    val id: Int? = null,
    val userId: Int,
    val brand: String,
    val model: String,
    val price: Int,
    val year: Int,
    val mileage: Int,
    val description: String,
    val photos: List<String>
)

@Serializable
data class AdDetailResponseDto(
    val id: Int,
    val userId: Int,
    val brand: String,
    val model: String,
    val price: Int,
    val year: Int,
    val mileage: Int,
    val description: String,
    val photos: List<String>,
    val sellerName: String,
    val sellerEmail: String
)
@Serializable
data class UpdateAdRequest(
    val userId: Int,
    val brand: String,
    val model: String,
    val price: Int,
    val year: Int,
    val mileage: Int,
    val description: String,
    val photos: List<String>
)

class AdsRepository {

    fun fetchAdsFromDB(brand: String?, maxPrice: Int?): List<CarAdDto> = transaction {
        var query = CarAdsTable.selectAll()

        brand?.let {
            if (it.isNotBlank()) {
                query = query.andWhere { CarAdsTable.brand eq it }
            }
        }

        maxPrice?.let { query = query.andWhere { CarAdsTable.price.lessEq(it) } }

        query.map { row ->
            val rawId = row[CarAdsTable.id]
            val adId = if (rawId is org.jetbrains.exposed.dao.id.EntityID<*>) {
                (rawId.value as Number).toInt()
            } else {
                (rawId as Number).toInt()
            }

            val images = CarImagesTable.select { CarImagesTable.carAdId eq row[CarAdsTable.id] }
                .map { it[CarImagesTable.imageUrl] }

            CarAdDto(
                id = adId,
                userId = if (row[CarAdsTable.userId] is org.jetbrains.exposed.dao.id.EntityID<*>) {
                    ((row[CarAdsTable.userId] as org.jetbrains.exposed.dao.id.EntityID<*>).value as Number).toInt()
                } else {
                    (row[CarAdsTable.userId] as Number).toInt()
                },
                brand = row[CarAdsTable.brand],
                model = row[CarAdsTable.model],
                price = row[CarAdsTable.price],
                year = row[CarAdsTable.year],
                mileage = row[CarAdsTable.mileage],
                description = row[CarAdsTable.description],
                photos = images
            )
        }
    }

    fun saveAdToDB(ad: CarAdDto): Int = transaction {
        val insertedId = CarAdsTable.insert {
            it[userId] = ad.userId
            it[brand] = ad.brand
            it[model] = ad.model
            it[price] = ad.price
            it[year] = ad.year
            it[mileage] = ad.mileage
            it[description] = ad.description
            it[createdAt] = LocalDateTime.now()
        }[CarAdsTable.id]

        ad.photos.forEach { url ->
            CarImagesTable.insert {
                it[carAdId] = insertedId
                it[imageUrl] = url
            }
        }

        if (insertedId is org.jetbrains.exposed.dao.id.EntityID<*>) {
            (insertedId.value as Number).toInt()
        } else {
            (insertedId as Number).toInt()
        }
    }

    fun fetchAdDetailFromDB(adId: Int): AdDetailResponseDto? = transaction {
        val adRow = CarAdsTable.select { CarAdsTable.id eq adId }.singleOrNull() ?: return@transaction null

        val images = CarImagesTable.select { CarImagesTable.carAdId eq adId }
            .map { it[CarImagesTable.imageUrl] }

        val rawUserId = adRow[CarAdsTable.userId]
        val userIdInt = if (rawUserId is org.jetbrains.exposed.dao.id.EntityID<*>) {
            (rawUserId.value as Number).toInt()
        } else {
            (rawUserId as Number).toInt()
        }

        // 3. Ищем продавца в таблице UsersTable, чтобы забрать его имя и email
        val userRow = UsersTable.select { UsersTable.id eq userIdInt }.singleOrNull()
        val sellerName = userRow?.get(UsersTable.username) ?: "Неизвестный продавец"
        val sellerEmail = userRow?.get(UsersTable.email) ?: "Email не указан"

        // 4. Собираем полный DTO для детального экрана приложения
        AdDetailResponseDto(
            id = adId,
            userId = userIdInt,
            brand = adRow[CarAdsTable.brand],
            model = adRow[CarAdsTable.model],
            price = adRow[CarAdsTable.price],
            year = adRow[CarAdsTable.year],
            mileage = adRow[CarAdsTable.mileage],
            description = adRow[CarAdsTable.description],
            photos = images,
            sellerName = sellerName,
            sellerEmail = sellerEmail
        )
    }

    fun deleteAdFromDB(adId: Int, currentUserId: Int): Boolean = transaction {
        val ad = CarAdsTable.select { CarAdsTable.id eq adId }.singleOrNull()
        if (ad == null) return@transaction false

        val ownerId = if (ad[CarAdsTable.userId] is org.jetbrains.exposed.dao.id.EntityID<*>) {
            ((ad[CarAdsTable.userId] as org.jetbrains.exposed.dao.id.EntityID<*>).value as Number).toInt()
        } else {
            (ad[CarAdsTable.userId] as Number).toInt()
        }

        if (ownerId != currentUserId) return@transaction false

        CarImagesTable.deleteWhere { CarImagesTable.carAdId eq adId }

        val rowsDeleted = CarAdsTable.deleteWhere { CarAdsTable.id eq adId }
        rowsDeleted > 0
    }

    fun updateAdInDB(adId: Int, request: UpdateAdRequest): Boolean = transaction {
        val ad = CarAdsTable.select { CarAdsTable.id eq adId }.singleOrNull() ?: return@transaction false

        val ownerId = if (ad[CarAdsTable.userId] is org.jetbrains.exposed.dao.id.EntityID<*>) {
            ((ad[CarAdsTable.userId] as org.jetbrains.exposed.dao.id.EntityID<*>).value as Number).toInt()
        } else {
            (ad[CarAdsTable.userId] as Number).toInt()
        }

        if (ownerId != request.userId) return@transaction false // Защита: чужой править нельзя

        val rowsUpdated = CarAdsTable.update({ CarAdsTable.id eq adId }) {
            it[CarAdsTable.brand] = request.brand
            it[CarAdsTable.model] = request.model
            it[CarAdsTable.price] = request.price
            it[CarAdsTable.year] = request.year
            it[CarAdsTable.mileage] = request.mileage
            it[CarAdsTable.description] = request.description
        }

        CarImagesTable.deleteWhere { CarImagesTable.carAdId eq adId }

        request.photos.forEach { url ->
            CarImagesTable.insert {
                it[CarImagesTable.carAdId] = adId
                it[CarImagesTable.imageUrl] = url
            }
        }

        rowsUpdated > 0
    }
}