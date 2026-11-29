package database.tables

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object Friendships : Table("friendship") {
    val userId = reference("user_id", Users)
    val friendId = reference("friend_id", Users)
    val status = varchar("status", 8)
    val createdAt = timestampWithTimeZone("created_at").databaseGenerated()

    override val primaryKey = PrimaryKey(userId, friendId)
}
