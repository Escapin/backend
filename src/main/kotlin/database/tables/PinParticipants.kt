package database.tables

import org.jetbrains.exposed.v1.core.Table

object PinParticipants : Table("pin_participant") {
    val pinId = reference("pin_id", Pins)
    val userId = reference("user_id", Users)

    override val primaryKey = PrimaryKey(pinId, userId)
}
