package database.tables

import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object Users : LongIdTable("users") {
    val username = text("username")
    val email = text("email").nullable()
    val passwordHash = text("password_hash").nullable()
    val name = text("name").nullable()
    val surname = text("surname").nullable()
    val homeCity = text("home_city").nullable()
    val profilePictureUrl = text("profile_picture_url").nullable()
    val bannerPictureUrl = text("banner_picture_url").nullable()
    val termsAcceptedAt = timestampWithTimeZone("terms_accepted_at")
    val createdAt = timestampWithTimeZone("created_at").databaseGenerated()
}
