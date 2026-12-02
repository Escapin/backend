package database.tables

import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.date

object Trips : LongIdTable("trip") {
    val userId = reference("user_id", Users)
    val title = text("title")
    val startDate = date("start_date").nullable()
    val endDate = date("end_date").nullable()
    val coverMediaId = optReference("cover_media_id", Medias)
}
