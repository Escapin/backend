package database.tables

import org.jetbrains.exposed.v1.core.Table

object PinMedias : Table("pin_media") {
    val pinId = reference("pin_id", Pins)
    val mediaId = reference("media_id", Medias)
    val position = short("position").default(0)

    override val primaryKey = PrimaryKey(pinId, mediaId)
}
