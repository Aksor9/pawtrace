package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

public val SettingsRepositoryContract: PortContract<SettingsRepository> =
    PortContract {
        case("starts with the defaults") { repository ->
            assertEquals(AppSettings.DEFAULT, repository.settings.first())
        }
        case("a change is seen, and undone by a reset") { repository ->
            repository.set(Defaults.UI_UNITS, Units.IMPERIAL).assertOk()
            repository.set(Defaults.POS_UERE_M, 8).assertOk()
            val changed = repository.settings.first()
            assertEquals(Units.IMPERIAL, changed[Defaults.UI_UNITS])
            assertEquals(8, changed[Defaults.POS_UERE_M])
            repository.reset(Defaults.UI_UNITS).assertOk()
            assertEquals(Units.METRIC, repository.settings.first()[Defaults.UI_UNITS])
            assertEquals(8, repository.settings.first()[Defaults.POS_UERE_M])
        }
        case("several change at once") { repository ->
            repository.set(Defaults.UI_UNITS, Units.IMPERIAL).assertOk()
            val chosen = UsageProfiles.choose(UsageProfile.LIVESTOCK, repository.settings.first())
            repository.update { UsageProfiles.choose(UsageProfile.LIVESTOCK, it) }.assertOk()
            assertEquals(chosen, repository.settings.first())
            repository.set(Defaults.ALERT_LEASH_DISTANCE_M, 50).assertOk()
            assertEquals(UsageProfile.CUSTOM, repository.settings.first()[Defaults.UI_USAGE_PROFILE])
        }
        case("a value out of range changes nothing") { repository ->
            repository.set(Defaults.POS_UERE_M, 0).assertFails(AppError.InvalidInput(Defaults.POS_UERE_M.key))
            assertEquals(AppSettings.DEFAULT, repository.settings.first())
        }
    }

private val name = SecretName("channel/pack")

public val SecretStoreContract: PortContract<SecretStore> =
    PortContract {
        case("a secret is read as it was written, until it is deleted") { store ->
            assertNull(store.read(name).assertOk())
            store.write(name, Secret(byteArrayOf(0, -1, 7))).assertOk()
            assertEquals(Secret(byteArrayOf(0, -1, 7)), store.read(name).assertOk())
            store.write(name, Secret("ñandú")).assertOk()
            assertEquals("ñandú", store.read(name).assertOk()?.revealText())
            assertNull(store.read(SecretName("another")).assertOk())
            store.delete(name).assertOk()
            assertNull(store.read(name).assertOk())
        }
        case("deleting a secret that does not exist is fine") { store ->
            store.delete(name).assertOk()
        }
        case("the text of a secret never shows it") { store ->
            store.write(name, Secret("hunter2")).assertOk()
            assertFalse("hunter2" in store.read(name).toString())
            assertFalse("hunter2" in store.toString())
        }
    }
