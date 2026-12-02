package database.tables

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object Friendships : Table("friendship") {
    val senderId = reference("sender_id", Users)
    val receiverId = reference("receiver_id", Users)
    val status = varchar("status", 20)
    val friendshipStartAt = timestampWithTimeZone("friendship_start_at").databaseGenerated().nullable()

    override val primaryKey = PrimaryKey(senderId, receiverId)
}
