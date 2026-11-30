package database.tables

import org.jetbrains.exposed.v1.core.Table

object PinMedias : Table("pin_media") {
    val idPin = reference("id_pin", Pins)
    val idMedia = reference("id_media", Medias)
    val position = short("position").default(0)

    override val primaryKey = PrimaryKey(idPin, idMedia)
}