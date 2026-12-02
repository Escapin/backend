package database.tables

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

object ListeAmis : Table("liste_amis") {
    val idSender = reference("id_sender", Users)
    val idReceiver = reference("id_receiver", Users)
    val status = varchar("status", 8)
    val friendship_start_at = timestampWithTimeZone("friendship_start_at").databaseGenerated().nullable()

    override val primaryKey = PrimaryKey(idSender, idReceiver)
}
