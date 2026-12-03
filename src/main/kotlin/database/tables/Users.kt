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
    val avatarMediaId = optReference("avatar_media_id", Medias)
    val bannerMediaId = optReference("banner_media_id", Medias)
    val termsAcceptedAt = timestampWithTimeZone("terms_accepted_at")
    val createdAt = timestampWithTimeZone("created_at").databaseGenerated()
}
