package features.friendList

import kotlinx.serialization.Serializable

@Serializable
data class Friend(
    val id: Long,
    val pseudo : String ,
    val name : String? ,
    val urlPhotoProfil : String? ,
)