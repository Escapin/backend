package security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64



class TokenHasher {

    private val secureRandom = SecureRandom();
    private val TOKEN_SIZE_BYTES = 32;
    fun generate():String{

       val randomBytes = ByteArray(TOKEN_SIZE_BYTES);
        //Générateur cryptographique, imprévisible contrairement à Random. Une seule instance, réutilisée.
        secureRandom.nextBytes(randomBytes);

        //32 octets aléatoires. Encodés en Base64 URL-safe pour passer sans souci dans une URL ou un header.
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    fun hash(token : String ):String{

        require(token.isNotEmpty()){"token can't be empty"}
        // SHA-256 suffit ici car le jeton est long, contrairement à un mot de passe.
        // Hash déterministe : le même jeton donne toujours le même hash, ce qui permet de le retrouver en base.
        val objDigest= MessageDigest.getInstance("SHA-256")
        val hashBytes =objDigest.digest(token.toByteArray(Charsets.UTF_8));
        return Base64.getUrlEncoder().encodeToString(hashBytes)
    }

}