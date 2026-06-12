package org.example.com.susu.app.database

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime
import org.example.com.susu.app.UserRole

object UsersTable : Table("users") {
    val id = integer("id").autoIncrement()
    val username = varchar("username", 50).uniqueIndex()
    val password = varchar("password", 100)
    val email = varchar("email", 100)

    val role = customEnumeration(
        name = "role",
        sql = "VARCHAR(20)",
        fromDb = { value -> UserRole.valueOf(value as String) },
        toDb = { it.name }
    ).default(UserRole.USER)

    val isBlocked = bool("is_blocked").default(false)

    override val primaryKey = PrimaryKey(id)
}

object CarAdsTable : Table("car_ads") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id")
    val brand = varchar("brand", 100)
    val model = varchar("model", 100)
    val price = integer("price")
    val year = integer("year")
    val mileage = integer("mileage")
    val description = text("description")
    val createdAt = datetime("created_at")

    override val primaryKey = PrimaryKey(id)
}

object CarImagesTable : Table("cars_images") {
    val id = integer("id").autoIncrement()
    val carAdId = integer("car_ad_id").references(CarAdsTable.id, onDelete = org.jetbrains.exposed.sql.ReferenceOption.CASCADE)
    val imageUrl = varchar("image_url", 512)

    override val primaryKey = PrimaryKey(id)
}