package ma.etherealmber.atlascommerce.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class DemoErrorFallbackTest {
    @Test
    fun quotaFallbackMatchesFrenchCopy() {
        assertEquals(
            "Trop d’essais de démo depuis ce réseau aujourd’hui. Réessayez demain.",
            demoErrorFallback("DEMO_QUOTA"),
        )
    }

    @Test
    fun expiryFallbackMatchesFrenchCopy() {
        assertEquals(
            "Vos 20 minutes de démo sont terminées : la base fictive a été réinitialisée. Nouvel essai possible dans 24 h.",
            demoErrorFallback("DEMO_EXPIRED"),
        )
    }

    @Test
    fun disabledFallbackMatchesFrenchCopy() {
        assertEquals(
            "Indisponible en mode démo : les sauvegardes et restaurations ne concernent que votre vraie base.",
            demoErrorFallback("DEMO_DISABLED"),
        )
    }

    @Test
    fun nonBlankServerErrorIsPassedThroughUnchanged() {
        val serverText = "\n  Le serveur a fourni ce message.  "
        assertEquals(serverText, demoErrorMessage("DEMO_UNAVAILABLE", serverText))
    }

    @Test
    fun blankServerErrorUsesExactFallback() {
        assertEquals(
            demoErrorFallback("DEMO_UNAVAILABLE"),
            demoErrorMessage("DEMO_UNAVAILABLE", "  "),
        )
    }

    @Test
    fun nonDemoErrorsDoNotUseDemoFallback() {
        assertEquals(null, demoErrorMessage("BAD_PASSWORD", null))
    }

    @Test
    fun jsonEscapedServerErrorIsDecodedVerbatimForSessionNotice() {
        assertEquals("Échec : \"démo\"\nRéessayez.", decodeJsonString("Échec : \\\"démo\\\"\\nRéessayez."))
    }

    @Test
    fun otherDemoErrorsUseUnavailableFallback() {
        assertEquals(
            "Le mode démo est momentanément indisponible. Réessayez plus tard.",
            demoErrorFallback("DEMO_UNAVAILABLE"),
        )
    }
}
