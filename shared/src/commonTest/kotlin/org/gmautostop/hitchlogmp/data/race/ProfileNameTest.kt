package org.gmautostop.hitchlogmp.data.race

import org.gmautostop.hitchlogmp.data.ProfileNameRequiredException
import org.gmautostop.hitchlogmp.data.toAppError
import org.gmautostop.hitchlogmp.domain.AppError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProfileNameTest {
    @Test
    fun codesRequireANonBlankName() {
        for (value in listOf(null, "", "  ")) {
            val failure = assertFailsWith<ProfileNameRequiredException> { requiredProfileName(value) }
            assertEquals(AppError.ProfileNameRequired, failure.toAppError())
        }
        assertEquals("Иван Петров", requiredProfileName(" Иван Петров "))
    }
}
