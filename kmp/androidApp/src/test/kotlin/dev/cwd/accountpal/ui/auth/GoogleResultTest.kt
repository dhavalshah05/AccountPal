package dev.cwd.accountpal.ui.auth

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GoogleResultTest {
    @Test
    fun cancellingOrReceivingATokenShowsNoMessage() {
        assertNull(GoogleResult.Cancelled.message())
        assertNull(GoogleResult.Token("secret").message())
    }

    @Test
    fun missingConfigurationAccountAndProviderFailureAreExplained() {
        assertNotNull(GoogleResult.MissingConfiguration.message())
        assertNotNull(GoogleResult.NoAccount.message())
        assertNotNull(GoogleResult.Failed.message())
    }
}
