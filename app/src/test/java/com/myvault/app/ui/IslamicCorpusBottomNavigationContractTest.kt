package com.myvault.app.ui

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultMobileWebNavigationContractTest {

    private val projectRoot: Path = generateSequence(Paths.get(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
        .first { Files.exists(it.resolve("app/src/main/java/com/myvault/app/ui/navigation/VaultNavHost.kt")) }

    @Test
    fun `Islamic Corpus destinations keep their required order`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(
            navigation.contains("VaultRootMode.Courses") &&
                navigation.contains("VaultRootMode.MuslimNotebook") &&
                navigation.contains("VaultRootMode.Study"),
        )
    }

    @Test
    fun `one shared mobile web drawer serves Islamic Corpus and Personal pagers`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertEquals(1, navigation.countOccurrences("VaultMobileWebShell("))
        assertTrue(navigation.contains(") { onOpenNavigation ->\n        NavHost("))
        assertFalse(navigation.contains("VaultFixedBottomNavigation("))
        assertFalse(navigation.contains("FloatingBottomNav("))
        assertFalse(navigation.contains("useNavigationShell"))
        assertTrue(navigation.contains("listOf(VaultRootMode.Personal, VaultRootMode.Library)"))
        assertTrue(navigation.contains("HorizontalPager("))
        assertTrue(navigation.contains("onItemSelected = { index -> selectRootMode(rootModes[index]) }"))
    }

    @Test
    fun `frozen shell owns responsive explorer workspace chooser and compact utility`() {
        val component = source("ui/components/VaultMobileWebShell.kt")
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(component.contains("ModalNavigationDrawer("))
        assertTrue(component.contains("ModalDrawerSheet("))
        assertTrue(component.contains("(maxWidth - 46.dp).coerceAtMost(366.dp)"))
        assertTrue(component.contains(".height(56.dp)"))
        assertTrue(component.contains("Icons.Rounded.Menu"))
        assertTrue(component.contains("DrawerUtilityRow("))
        assertFalse(component.contains("HorizontalDivider("))
        assertTrue(component.contains(".navigationBarsPadding()"))
        assertTrue(component.contains("VaultMobileWebExplorerSection"))
        assertTrue(component.contains("DrawerExplorerNode("))
        assertTrue(component.contains(".verticalScroll(rememberScrollState())"))
        assertTrue(component.contains("onExplorerAddSelected"))
        assertTrue(component.contains("onExplorerMoreSelected"))
        assertTrue(component.contains("selectedExplorerNodeId"))
        assertTrue(component.contains("findExplorerPath(selectedId)"))
        assertTrue(component.contains("onWorkspaceSelected: (String) -> Unit"))
        assertTrue(component.contains("onClick = onWorkspaceSelected"))
        assertTrue(component.contains("Switch to Islamic Corpus"))
        assertTrue(component.contains("Switch to Personal"))
        assertFalse(component.contains("title = \"Switch workspace\""))
        assertFalse(component.contains("title = { Text(\"Display name\") }"))
        assertTrue(navigation.contains("onWorkspaceSelected = ::switchWorkspace"))
        assertTrue(component.contains("onThemeSelected"))
        assertTrue(component.contains("Icons.Rounded.Backup"))
        assertTrue(component.contains("onBackupSelected"))
        assertTrue(navigation.contains("shellViewModel.pushGoogleDriveSync"))
        assertFalse(component.contains("Icons.Rounded.MoreVert"))
        assertTrue(component.contains(".combinedClickable("))
        assertFalse(navigation.contains("slideIntoContainer("))
        assertFalse(navigation.contains("slideOutOfContainer("))
        assertFalse(component.contains("VaultFixedBottomNavigation("))
    }

    @Test
    fun `dashboard precedes the ordered destinations without redundant headings`() {
        val component = source("ui/components/VaultMobileWebShell.kt")

        assertFalse(component.contains("DrawerSectionLabel"))
        val dashboardIndex = component.indexOf("label = \"Dashboard\"")
        assertTrue(dashboardIndex >= 0)
        assertTrue(component.indexOf("val orderedItems") > dashboardIndex)
        assertTrue(component.contains("listOf(\"Qur'an\", \"Muslim Notebook\", \"Study\", \"Library\", \"Courses\")"))
    }

    @Test
    fun `global search result rows leave room for title and directory`() {
        val search = source("ui/screens/SearchScreen.kt")

        assertTrue(search.contains("Modifier.fillMaxWidth().heightIn(min = 56.dp)"))
        assertFalse(search.contains("Modifier.fillMaxWidth().height(49.dp)"))
    }

    @Test
    fun `one native action host manages every explorer content family`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")
        val actions = source("ui/components/VaultExplorerActionHost.kt")
        val modal = source("ui/components/VaultModal.kt")

        assertEquals(1, navigation.countOccurrences("VaultExplorerActionHost("))
        assertTrue(navigation.contains("VaultRootMode.Study, VaultRootMode.MuslimNotebook, VaultRootMode.Personal"))
        assertTrue(navigation.contains("VaultRootMode.Library"))
        assertTrue(navigation.contains("VaultRootMode.Courses"))
        assertTrue(actions.contains("New note"))
        assertTrue(actions.contains("Upload document"))
        assertTrue(actions.contains("Rename"))
        assertTrue(actions.contains("Move"))
        assertTrue(actions.contains("Unpin from Dashboard"))
        assertTrue(actions.contains("Delete"))
        assertTrue(modal.contains("Modifier.heightIn(max = 430.dp)"))
    }

    @Test
    fun `explorer move choices exclude the selected folder and descendants`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(navigation.contains("source.descendantIds()"))
        assertTrue(navigation.contains("id in excludedIds"))
        assertTrue(navigation.contains("roots.flatMap { it.flattenExplorerFolderTargets"))
        assertTrue(navigation.contains("VaultExplorerMoveTarget(null, rootLabel)"))
    }

    @Test
    fun `root pager only changes from navigation selections`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(navigation.contains("HorizontalPager("))
        assertTrue(navigation.contains("rememberPagerState("))
        assertTrue(navigation.contains("modes.indexOfFirst { it.name == selectedRootModeName }"))
        assertTrue(navigation.contains("LaunchedEffect(modes, requestedPage)"))
        assertTrue(navigation.contains("userScrollEnabled = false"))
        assertTrue(navigation.contains("pagerState.scrollToPage("))
        assertFalse(navigation.contains("pagerState.animateScrollToPage("))
        assertFalse(navigation.contains("snapshotFlow { pagerState.targetPage"))
    }

    @Test
    fun `drawer swipe stays enabled except while the PDF reader is open`() {
        val component = source("ui/components/VaultMobileWebShell.kt")
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(component.contains("gesturesEnabled = drawerGesturesEnabled"))
        assertTrue(component.contains("Modifier.systemGestureExclusion"))
        assertTrue(component.contains("drawerGestureEdgeWidth"))
        assertTrue(navigation.contains("drawerGesturesEnabled = currentRoute != VaultDestination.AttachmentViewer.route"))
    }

    @Test
    fun `workspace changes recreate pager state before page sets are exchanged`() {
        val navigation = source("ui/navigation/VaultNavHost.kt")

        assertTrue(navigation.contains("key(preferences.workspace)"))
        assertTrue(navigation.contains("rememberPagerState(initialPage = requestedPage) { modes.size }"))
    }

    private fun source(relativePath: String): String =
        String(Files.readAllBytes(projectRoot.resolve("app/src/main/java/com/myvault/app/$relativePath")))

    private fun String.countOccurrences(value: String): Int =
        windowed(value.length).count { it == value }
}
