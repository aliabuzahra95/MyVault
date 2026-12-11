package com.myvault.app.ui

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardStartupRoutingContractTest {

    private val projectRoot: Path = generateSequence(Paths.get(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
        .first { Files.exists(it.resolve("app/src/main/java/com/myvault/app/ui/navigation/VaultNavHost.kt")) }

    @Test
    fun `normal startup begins at Dashboard and a cold search action starts directly in Qur’an search`() {
        val navigation = String(
            Files.readAllBytes(projectRoot.resolve("app/src/main/java/com/myvault/app/ui/navigation/VaultNavHost.kt")),
        )

        assertTrue(navigation.contains("startDestination = startRoute"))
        assertTrue(navigation.contains("if (pendingQuranSearchRequest != 0L) VaultDestination.QuranSearch.route"))
        assertTrue(navigation.contains("else VaultDestination.Dashboard.route"))
        assertFalse(navigation.contains("startDestination = VaultDestination.Home.route"))
        assertFalse(navigation.contains("popBackStack(VaultDestination.Home.route"))
        assertTrue(navigation.contains("navigateToVaultRoot(VaultDestination.Knowledge.route)"))
        assertFalse(navigation.contains("defaultLandingHandled"))
    }

    @Test
    fun `only a fresh activity launch reads the original widget intent`() {
        val activity = String(
            Files.readAllBytes(projectRoot.resolve("app/src/main/java/com/myvault/app/MainActivity.kt")),
        )
        val freshLaunch = """
            |        if (savedInstanceState == null) {
            |            handleQuranWidgetIntent(intent)
            |            handleNoteWidgetIntent(intent)
            |        }
        """.trimMargin()
        assertTrue(activity.contains(freshLaunch))
    }
}
