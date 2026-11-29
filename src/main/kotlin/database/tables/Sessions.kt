package database.tables

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object Sessions : LongIdTable("session") {
    val userId = reference("user_id", Users, onDelete = ReferenceOption.CASCADE)
    val deviceName = text("device_name").nullable()
    val createdAt = timestampWithTimeZone("created_at").databaseGenerated()
    val revokedAt = timestampWithTimeZone("revoked_at").nullable()
}
