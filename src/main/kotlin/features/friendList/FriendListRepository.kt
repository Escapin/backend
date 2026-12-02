package features.friendList

import database.tables.ListeAmis
import database.tables.Users
import database.tables.Users.pseudo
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
        ListeAmis.selectAll().where {
            (((ListeAmis.idSender eq a) and (ListeAmis.idReceiver eq b)) or
                    ((ListeAmis.idSender eq b) and (ListeAmis.idReceiver eq a))) and
                    (ListeAmis.status eq "Accepte")
        }.limit(1).count() > 0
    }
    suspend fun getAllFriends(userId: Long): List<Friend> = suspendTransaction(database) {
        // 1. Les ids des amis (dans les deux sens)
        val friendIds = ListeAmis
            .selectAll()
            .where {
                (ListeAmis.status eq "Accepte") and
                        ((ListeAmis.idSender eq userId) or (ListeAmis.idReceiver eq userId))
            }
            .map { row ->
                val sender = row[ListeAmis.idSender].value
                //si l'id en argument est celui de l'ami alors on prend l'idFriend
                if (sender == userId) row[ListeAmis.idReceiver].value else sender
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
                    pseudo = row[Users.pseudo],
                    name = row[Users.name],
                    urlPhotoProfil = row[Users.urlPhotoProfil],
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
        ListeAmis.join(Users, JoinType.INNER, ListeAmis.idSender, Users.id)
            .select(Users.id, Users.pseudo, Users.name, Users.urlPhotoProfil)
            .where { (ListeAmis.idReceiver eq idUser) and (ListeAmis.status eq "En_attente") }
            .map {
                Friend(                         // renvoie un objet Dto User
                    id = it[Users.id].value,
                    pseudo = it[Users.pseudo],
                    name = it[Users.name],
                    urlPhotoProfil = it[Users.urlPhotoProfil],
                    )
                }.toList()
        }


    //supprimer un ami de la liste d'ami
    suspend fun removeFriend(idUser: Long, idFriend: Long): Boolean = suspendTransaction(database){
        ListeAmis.deleteWhere {
            (((idSender eq idUser) and (idReceiver eq idFriend)) or
                    ((idSender eq idFriend) and (idReceiver eq idUser))) and
                    (status eq "Accepte")
        } > 0
    }


    //envoyer une demande d'ami
    suspend fun sendFriendRequest(idUser: Long, idFriend: Long):FriendRequestOutcome = suspendTransaction(database){
        // Verification si l'utilisateur a deja recu une demande de la part du receveur
       val friendRequestAlreadyReceived = getFriendRequests(idUser).any{ it.id == idFriend }
        //si la demande a deja ete envoyee alors on met a jour la table
        if(friendRequestAlreadyReceived){
            ListeAmis.update({( ListeAmis.idSender eq idFriend) and (ListeAmis.idReceiver eq idUser) and (ListeAmis.status eq "En_attente")}){
                it[ListeAmis.status] = "Accepte"
                it[ListeAmis.friendship_start_at] = OffsetDateTime.now(ZoneOffset.UTC)
            }
            return@suspendTransaction FriendRequestOutcome.ACCEPTED
        }else{
            //si la aucune demande venant de l'autre utilisateur
            ListeAmis.insert{
                it[ListeAmis.idSender] = idUser
                it[ListeAmis.idReceiver] = idFriend
                it[ListeAmis.status] = "En_attente"
            }

            return@suspendTransaction FriendRequestOutcome.SENT
        }
    }


    //accepter une demande d'ami
    suspend fun acceptFriendRequest(idUser: Long, idsender: Long):Boolean = suspendTransaction(database){
        ListeAmis.update({( ListeAmis.idSender eq idsender) and (ListeAmis.idReceiver eq idUser) and (ListeAmis.status eq "En_attente")}){
            it[ListeAmis.status] = "Accepte"
            it[ListeAmis.friendship_start_at] = OffsetDateTime.now(ZoneOffset.UTC)
        }>0
    }


    // refuser une demande d'ami
    suspend fun refuseFriendRequest(idUser: Long, idSender: Long):Boolean = suspendTransaction(database){
        // lors d'un refus la ligne est supprimé , on ne notifie pas le refus
        ListeAmis.deleteWhere {
            (( (ListeAmis.idSender eq idSender) and (ListeAmis.idReceiver eq idUser) and (status eq "En_attente") ))
        } > 0
    }

    //voir les demandes  envoyées en attente
    suspend fun getSentRequests(idUser:Long): List<Friend> = suspendTransaction(database){
        //identique à la méthode getFriendRequests sauf qu'ici on récupère les idReceiver car nous sommes
        // celui qui émet la demande
        ListeAmis.join(Users, JoinType.INNER, ListeAmis.idReceiver, Users.id)
            .select(Users.id, Users.pseudo, Users.name, Users.urlPhotoProfil)
            .where { (ListeAmis.idSender eq idUser) and (ListeAmis.status eq "En_attente") }
            .map {
                Friend(
                    id = it[Users.id].value,
                    pseudo = it[Users.pseudo],
                    name = it[Users.name],
                    urlPhotoProfil = it[Users.urlPhotoProfil],
                )
            }.toList()
    }
    //annuler une demande envoyée
    suspend fun cancelFriendRequest(idUser: Long, idReceiver: Long):Boolean = suspendTransaction(database){
        // ici l'utilisateur supprime sa demande
        ListeAmis.deleteWhere {
            (( (ListeAmis.idSender eq idUser) and (ListeAmis.idReceiver eq idReceiver) and (status eq "En_attente") ))
        } > 0
    }
    // rechercher des utilisateurs par pseudo
    suspend fun searchUsers(idUser: Long, query: String): List<Friend> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()

        return suspendTransaction(database) {
            Users.select(Users.id, Users.pseudo, Users.name, Users.urlPhotoProfil)
                .where { (Users.pseudo.lowerCase() like "%$q%") and (Users.id neq idUser) }
                .orderBy(Users.pseudo)
                .limit(20)
                .map {
                    Friend(
                        id = it[Users.id].value,
                        pseudo = it[Users.pseudo],
                        name = it[Users.name],
                        urlPhotoProfil = it[Users.urlPhotoProfil],
                    )
                }
                .toList()
        }
    }


}