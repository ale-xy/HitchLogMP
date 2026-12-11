package org.gmautostop.hitchlogmp.domain.logic

import kotlin.random.Random

/**
 * Invite code «Мой код для гонок» (§5.1): 8 symbols of an unambiguous alphabet, shown as
 * `K7QF-2MXA`, stored normalized without the dash (`userCodes/K7QF2MXA`). The alphabet has no
 * 0/O, 1/I/L — 31 symbols, 31^8 ≈ 8.5·10^11 codes. Must match the regex in firestore.rules.
 */
object InviteCode {
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    const val LENGTH = 8

    fun generate(random: Random = Random.Default): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /**
     * Normalizes what a person typed or pasted: case, spaces and dashes are ignored.
     * Returns null if the result is not a valid code.
     */
    fun normalize(input: String): String? {
        val code = input.filterNot { it.isWhitespace() || it == '-' }.uppercase()
        return code.takeIf { isValid(it) }
    }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }

    /** `K7QF2MXA` → `K7QF-2MXA`. */
    fun format(code: String): String =
        if (code.length == LENGTH) code.substring(0, 4) + "-" + code.substring(4) else code
}
