package kz.example.splitbill.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidatorTest {
    @Test fun email() {
        listOf("a@b.kz", " name.surname+tag@mail.example.com ").forEach { assertNull(it, AuthValidator.email(it)) }
        listOf("", "abc", "a@b", "a b@c.kz", "@c.kz", "a@@c.kz").forEach { assertNotNull(it, AuthValidator.email(it)) }
    }

    @Test fun newPassword() {
        assertNull(AuthValidator.newPassword("abcdef12"))
        listOf("", "abc12", "abcdefgh", "12345678").forEach { assertNotNull(it, AuthValidator.newPassword(it)) }
    }

    @Test fun confirmationAndName() {
        assertNull(AuthValidator.confirmation("abcdef12", "abcdef12"))
        assertEquals("Пароли не совпадают", AuthValidator.confirmation("abcdef12", "abcdef13"))
        assertNull(AuthValidator.name("Айсултан"))
        assertNotNull(AuthValidator.name("   "))
        assertNotNull(AuthValidator.name("x".repeat(31)))
    }

    @Test fun nameFallsBackToEmail() {
        assertEquals("ali", AuthUser("1", "ali@mail.kz", null, null).nameOrEmail)
        assertEquals("Али", AuthUser("1", "ali@mail.kz", " Али ", null).nameOrEmail)
    }
}
