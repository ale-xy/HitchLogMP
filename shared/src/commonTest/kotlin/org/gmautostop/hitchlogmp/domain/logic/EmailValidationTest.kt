package org.gmautostop.hitchlogmp.domain.logic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmailValidationTest {
    @Test
    fun emailChecksMissingAndMalformedAddresses() {
        assertEquals(CredentialError.EMPTY_EMAIL, EmailValidation.email("  "))
        assertEquals(CredentialError.INVALID_EMAIL, EmailValidation.email("a@example"))
        assertEquals(CredentialError.INVALID_EMAIL, EmailValidation.email("a b@example.org"))
        assertNull(EmailValidation.email("a+b@example.org"))
    }

    @Test
    fun passwordAndConfirmationPreserveWhitespace() {
        assertEquals(CredentialError.EMPTY_PASSWORD, EmailValidation.password("      "))
        assertEquals(CredentialError.WEAK_PASSWORD, EmailValidation.password("12345"))
        assertNull(EmailValidation.password("123456"))
        assertEquals(CredentialError.PASSWORD_MISMATCH, EmailValidation.confirmation("123456 ", "123456"))
        assertNull(EmailValidation.confirmation("123456 ", "123456 "))
    }
}
