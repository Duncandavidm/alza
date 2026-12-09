package app.monavi.core

import app.monavi.data.model.AIQuotaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

/** El cliente nunca debe ver "Edge Function returned a non-2xx status code". */
class AIErrorTests {
    private fun message(failure: AIFailure): String =
        AIErrorMessage.friendlyAIError(failure, action = "responder tu pregunta")

    @Test
    fun testTooManyRequests() {
        val msg = message(AIFailure.Http(429, ""))
        assertTrue(msg.contains("muchas consultas"))
        assertFalse(msg.lowercase().contains("non-2xx"))
    }

    @Test
    fun testQuotaMessageFromServerIsShownAsIs() {
        val body = """{"error": "Usaste tus 100 preguntas de este mes. Se renuevan el 1 de diciembre.", "code": "ai_quota"}"""
        val error = AIFailure.Http(429, body)
        assertEquals("Usaste tus 100 preguntas de este mes. Se renuevan el 1 de diciembre.", message(error))
        assertEquals("Usaste tus 100 preguntas de este mes. Se renuevan el 1 de diciembre.", AIErrorMessage.userMessage(error))
    }

    @Test
    fun testServerMessageOnlyFor429() {
        val body = """{"error": "Internal"}"""
        assertNull(AIErrorMessage.userMessage(AIFailure.Http(500, body)))
        assertNull(AIErrorMessage.userMessage(AIFailure.Http(429, "no json")))
    }

    @Test
    fun testAskQuotaCaption() {
        assertEquals("Te quedan 97 preguntas este mes", AIQuotaEntry(used = 3, limit = 100, remaining = 97, period = "month").askCaption)
        assertEquals("Te queda 1 pregunta este mes", AIQuotaEntry(used = 99, limit = 100, remaining = 1, period = "month").askCaption)
        assertEquals("Ya no te quedan preguntas este mes", AIQuotaEntry(used = 100, limit = 100, remaining = 0, period = "month").askCaption)
    }

    @Test
    fun testServerErrorIsFriendly() {
        for (code in listOf(500, 502, 503)) {
            val msg = message(AIFailure.Http(code, ""))
            assertTrue("code $code", msg.contains("no está disponible"))
            assertFalse(msg.contains("status code"))
        }
    }

    @Test
    fun testClientErrorFallsBackToGenericMessage() {
        // Un 400 no tiene mensaje propio: cae al generico, nunca al tecnico.
        val msg = message(AIFailure.Http(400, ""))
        assertEquals("No se pudo responder tu pregunta. Intenta de nuevo más tarde.", msg)
    }

    @Test
    fun testNoConnection() {
        // URLError(.notConnectedToInternet) de iOS = UnknownHostException en la JVM.
        val msg = message(AIFailure.from(UnknownHostException("sin red")))
        assertTrue(msg.contains("conexión"))
    }

    @Test
    fun testUnknownErrorIsGeneric() {
        class Weird : Exception()
        assertEquals("No se pudo responder tu pregunta. Intenta de nuevo más tarde.", message(AIFailure.from(Weird())))
    }
}
