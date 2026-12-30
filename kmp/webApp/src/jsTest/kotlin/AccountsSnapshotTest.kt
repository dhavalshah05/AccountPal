import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.feature.accounts.create.CreateAccountStatus
import dev.cwd.accountpal.feature.accounts.edit.EditAccountStatus
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsEmptyReason
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountsSnapshotTest {
    @Test
    fun createAccountStatusesMatch() {
        assertSameNames(CreateAccountStatus.entries, WebCreateAccountStatus.entries)
    }

    @Test
    fun editAccountStatusesMatch() {
        assertSameNames(EditAccountStatus.entries, WebEditAccountStatus.entries)
    }

    @Test
    fun accountTypeNamesMatchInBothDirections() {
        assertSameNames(AccountType.entries, WebAccountType.entries)
    }

    @Test
    fun filterNamesMatchInBothDirections() {
        assertSameNames(AccountFilter.entries, WebAccountFilter.entries)
    }

    @Test
    fun accountUsageNamesMatchInBothDirections() {
        assertSameNames(AccountUsage.entries, WebAccountUsage.entries)
    }

    @Test
    fun accountErrorNamesMatch() {
        assertSameNames(AccountError.entries, WebAccountError.entries)
    }

    @Test
    fun commonErrorNamesMatch() {
        assertSameNames(CommonError.entries, WebCommonError.entries)
    }

    @Test
    fun emptyReasonNamesMatch() {
        assertSameNames(AccountsEmptyReason.entries, WebEmptyReason.entries)
    }

    private fun assertSameNames(shared: List<Enum<*>>, web: List<Enum<*>>) {
        assertEquals(shared.map { it.name }.toSet(), web.map { it.name }.toSet())
    }
}
