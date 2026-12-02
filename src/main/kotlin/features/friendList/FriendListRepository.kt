package features.friendList

import database.tables.Friendships
import database.tables.Users
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.deleteWhere
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.select
import org.jetbrains.exposed.v1.r2dbc.selectAll
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import org.jetbrains.exposed.v1.r2dbc.update
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.coroutines.suspendCoroutine

class FriendListRepository(private val database : R2dbcDatabase) {

    //  sont-ils déjà amis (dans un sens ou dans l'autre) ?
    suspend fun areFriends(a: Long, b: Long): Boolean = suspendTransaction(database) {
        Friendships.selectAll().where {
            (((Friendships.senderId eq a) and (Friendships.receiverId eq b)) or
                    ((Friendships.senderId eq b) and (Friendships.receiverId eq a))) and
                    (Friendships.status eq "accepted")
        }.limit(1).count() > 0
    }
    suspend fun getAllFriends(userId: Long): List<Friend> = suspendTransaction(database) {
        // 1. Les ids des amis (dans les deux sens)
        val friendIds = Friendships
            .selectAll()
            .where {
                (Friendships.status eq "accepted") and
                        ((Friendships.senderId eq userId) or (Friendships.receiverId eq userId))
            }
            .map { row ->
                val sender = row[Friendships.senderId].value
                //si l'id en argument est celui de l'ami alors on prend l'idFriend
                if (sender == userId) row[Friendships.receiverId].value else sender
            }
            .toList()

        if (friendIds.isEmpty()) return@suspendTransaction emptyList()

        // 2. Les infos de chaque ami
        Users
            .selectAll()
            .where { Users.id inList friendIds }
            .map { row ->
                Friend(
                    id = row[Users.id].value,
                    pseudo = row[Users.username],
                    name = row[Users.name],
                    avatarMediaId = row[Users.avatarMediaId]?.value?.toString(),
                )
            }
            .toList()
    }

    //récupérer les demandes d'ami reçues
    suspend fun  getFriendRequests( idUser : Long): List<Friend> = suspendTransaction(database){
        // Jointure entre la table liste_amis et User pour récupérer les informations sur l'utilisateur
        //qui émit la demande d'ami
        // join = jointure , inner = garde seulement les lignes avec une correspondance
        // en associant idSender à idUser donc celui qui a envoyé la demande
        Friendships.join(Users, JoinType.INNER, Friendships.senderId, Users.id)
            .select(Users.id, Users.username, Users.name, Users.avatarMediaId)
            .where { (Friendships.receiverId eq idUser) and (Friendships.status eq "pending") }
            .map {
                Friend(                         // renvoie un objet Dto User
                    id = it[Users.id].value,
                    pseudo = it[Users.username],
                    name = it[Users.name],
                    avatarMediaId = it[Users.avatarMediaId]?.value?.toString(),
                    )
                }.toList()
        }


    //supprimer un ami de la liste d'ami
    suspend fun removeFriend(idUser: Long, idFriend: Long): Boolean = suspendTransaction(database){
        Friendships.deleteWhere {
            (((senderId eq idUser) and (receiverId eq idFriend)) or
                    ((senderId eq idFriend) and (receiverId eq idUser))) and
                    (status eq "accepted")
        } > 0
    }


    //envoyer une demande d'ami
    suspend fun sendFriendRequest(idUser: Long, idFriend: Long):FriendRequestOutcome = suspendTransaction(database){
        // Verification si l'utilisateur a deja recu une demande de la part du receveur
       val friendRequestAlreadyReceived = getFriendRequests(idUser).any{ it.id == idFriend }
        //si la demande a deja ete envoyee alors on met a jour la table
        if(friendRequestAlreadyReceived){
            Friendships.update({( Friendships.senderId eq idFriend) and (Friendships.receiverId eq idUser) and (Friendships.status eq "pending")}){
                it[Friendships.status] = "accepted"
                it[Friendships.friendshipStartAt] = OffsetDateTime.now(ZoneOffset.UTC)
            }
            return@suspendTransaction FriendRequestOutcome.ACCEPTED
        }else{
            //si la aucune demande venant de l'autre utilisateur
            Friendships.insert{
                it[Friendships.senderId] = idUser
                it[Friendships.receiverId] = idFriend
                it[Friendships.status] = "pending"
            }

            return@suspendTransaction FriendRequestOutcome.SENT
        }
    }


    //accepter une demande d'ami
    suspend fun acceptFriendRequest(idUser: Long, idsender: Long):Boolean = suspendTransaction(database){
        Friendships.update({( Friendships.senderId eq idsender) and (Friendships.receiverId eq idUser) and (Friendships.status eq "pending")}){
            it[Friendships.status] = "accepted"
            it[Friendships.friendshipStartAt] = OffsetDateTime.now(ZoneOffset.UTC)
        }>0
    }


    // refuser une demande d'ami
    suspend fun refuseFriendRequest(idUser: Long, idSender: Long):Boolean = suspendTransaction(database){
        // lors d'un refus la ligne est supprimé , on ne notifie pas le refus
        Friendships.deleteWhere {
            (( (Friendships.senderId eq idSender) and (Friendships.receiverId eq idUser) and (status eq "pending") ))
        } > 0
    }

    //voir les demandes  envoyées en attente
    suspend fun getSentRequests(idUser:Long): List<Friend> = suspendTransaction(database){
        //identique à la méthode getFriendRequests sauf qu'ici on récupère les idReceiver car nous sommes
        // celui qui émet la demande
        Friendships.join(Users, JoinType.INNER, Friendships.receiverId, Users.id)
            .select(Users.id, Users.username, Users.name, Users.avatarMediaId)
            .where { (Friendships.senderId eq idUser) and (Friendships.status eq "pending") }
            .map {
                Friend(
                    id = it[Users.id].value,
                    pseudo = it[Users.username],
                    name = it[Users.name],
                    avatarMediaId = it[Users.avatarMediaId]?.value?.toString(),
                )
            }.toList()
    }
    //annuler une demande envoyée
    suspend fun cancelFriendRequest(idUser: Long, idReceiver: Long):Boolean = suspendTransaction(database){
        // ici l'utilisateur supprime sa demande
        Friendships.deleteWhere {
            (( (Friendships.senderId eq idUser) and (Friendships.receiverId eq idReceiver) and (status eq "pending") ))
        } > 0
    }
    // rechercher des utilisateurs par pseudo
    suspend fun searchUsers(idUser: Long, query: String): List<Friend> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()

        return suspendTransaction(database) {
            Users.select(Users.id, Users.username, Users.name, Users.avatarMediaId)
                .where { (Users.username.lowerCase() like "%$q%") and (Users.id neq idUser) }
                .orderBy(Users.username)
                .limit(20)
                .map {
                    Friend(
                        id = it[Users.id].value,
                        pseudo = it[Users.username],
                        name = it[Users.name],
                        avatarMediaId = it[Users.avatarMediaId]?.value?.toString(),
                    )
                }
                .toList()
        }
    }


}