package dev.leonidaremote

import dev.leonidaremote.loader.StartupAction
import dev.leonidaremote.loader.StartupInput
import dev.leonidaremote.loader.decideStartup
import dev.leonidaremote.research.LeonidaBuild
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StartupTest {
    @Test fun unreviewedLaunchProfileCannotFallBackToAnotherStoredOriginal() {
        assertEquals(StartupAction.WAIT_MENU,decideStartup(input().copy(launchProfileAllowed=false)).action)
        assertEquals(StartupAction.WAIT_MENU,decideStartup(input(storyConfirmed=false).copy(launchProfileAllowed=false)).action)
    }
    private fun input(
        simulator: Boolean = false,
        host: String = "10.0.0.8",
        managerDetected: Boolean = true,
        debuggerReachable: Boolean = true,
        foregroundPid: Int? = 42,
        foregroundTitle: String? = LeonidaBuild.TITLE,
        foregroundVersion: String? = LeonidaBuild.APP_VERSION,
        menuCheckFailed: Boolean = false,
        menuIdentified: Boolean = false,
        hookReady: Boolean = false,
        storyConfirmed: Boolean = true,
        residencePhone: Boolean = false,
        phoneFile: Boolean = false,
        storedMatches: Int = 1,
        storedSelected: Boolean = false,
        launchPid: Int? = null,
    ) = StartupInput(
        simulator, host, managerDetected, debuggerReachable, foregroundPid, foregroundTitle, foregroundVersion,
        menuCheckFailed, menuIdentified, hookReady, storyConfirmed, residencePhone, phoneFile, storedMatches,
        storedSelected, launchPid,
    )

    @Test fun demoAndClosedNetworkDoNotLaunch() {
        assertEquals(StartupAction.OFFLINE, decideStartup(input(simulator = true)).action)
        assertEquals(StartupAction.OFFLINE, decideStartup(input(host = "")).action)
        assertEquals(StartupAction.OFFLINE, decideStartup(input(host = "8.8.8.8")).action)
        assertFalse(decideStartup(input()).liveEnabled)
    }

    @Test fun missingDebuggerExplainsTheAutoloader() {
        val decision = decideStartup(input(debuggerReachable = false))
        assertEquals(StartupAction.WAIT_DEBUGGER, decision.action)
        assertEquals(true, decision.detail.contains("autoloader"))
    }

    @Test fun managerMustAnswerBeforeAStoredLaunch() {
        assertEquals(StartupAction.WAIT_MANAGER, decideStartup(input(managerDetected = false)).action)
        assertEquals(StartupAction.LAUNCH, decideStartup(input(managerDetected = false, residencePhone = true, phoneFile = true)).action)
    }

    @Test fun waitsForThePinnedGameAndRefusesAnotherVersion() {
        assertEquals(StartupAction.WAIT_GAME, decideStartup(input(foregroundPid = null, foregroundTitle = null)).action)
        assertEquals(StartupAction.WAIT_GAME, decideStartup(input(foregroundTitle = "CUSA00000")).action)
        assertEquals(StartupAction.WRONG_GAME, decideStartup(input(foregroundVersion = "00.001.000")).action)
    }

    @Test fun storyConfirmationIsRequiredBeforeTheFirstLaunch() {
        assertEquals(StartupAction.ASK_STORY, decideStartup(input(storyConfirmed = false)).action)
    }

    @Test fun anIdentifiedMenuIsNotLaunchedAgain() {
        val ready = decideStartup(input(menuIdentified = true, hookReady = true, storyConfirmed = false))
        assertEquals(StartupAction.READY, ready.action)
        assertEquals(StartupAction.WAIT_MENU, decideStartup(input(menuIdentified = true, hookReady = false)).action)
        assertEquals(StartupAction.WAIT_MENU, decideStartup(input(launchPid = 42)).action)
        assertEquals(StartupAction.LAUNCH, decideStartup(input(launchPid = 41)).action)
    }

    @Test fun aFailedMenuCheckDoesNotLaunch() {
        assertEquals(StartupAction.WAIT_MENU, decideStartup(input(menuCheckFailed = true)).action)
    }

    @Test fun missingOrAmbiguousElfDoesNotLaunch() {
        assertEquals(StartupAction.NEED_ELF, decideStartup(input(storedMatches = 0)).action)
        assertEquals(StartupAction.NEED_ELF, decideStartup(input(storedMatches = 2, storedSelected = false)).action)
        assertEquals(StartupAction.LAUNCH, decideStartup(input(storedMatches = 2, storedSelected = true)).action)
    }
}
