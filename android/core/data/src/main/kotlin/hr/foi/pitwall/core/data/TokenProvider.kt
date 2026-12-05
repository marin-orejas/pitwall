package hr.foi.pitwall.core.data

fun interface TokenProvider {
    fun idToken(): String?
}
