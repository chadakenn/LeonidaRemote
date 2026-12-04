package dev.leonidaremote.loader

import dev.leonidaremote.research.LeonidaBuild

enum class StartupAction {
    OFFLINE,
    WAIT_DEBUGGER,
    WAIT_MANAGER,
    WAIT_GAME,
    WRONG_GAME,
    ASK_STORY,
    NEED_ELF,
    LAUNCH,
    WAIT_MENU,
    READY,
}

data class StartupInput(
    val simulator: Boolean,
    val host: String,
    val managerDetected: Boolean,
    val debuggerReachable: Boolean,
    val foregroundPid: Int?,
    val foregroundTitle: String?,
    val foregroundVersion: String?,
    val menuCheckFailed: Boolean,
    val menuIdentified: Boolean,
    val hookReady: Boolean,
    val storyConfirmed: Boolean,
    val residencePhone: Boolean,
    val phoneFile: Boolean,
    val storedMatches: Int,
    val storedSelected: Boolean,
    val launchPid: Int?,
    val launchProfileAllowed: Boolean = true,
)

data class StartupDecision(val action: StartupAction, val detail: String) {
    val liveEnabled = false
}

fun decideStartup(input: StartupInput): StartupDecision {
    fun decision(action: StartupAction, detail: String) = StartupDecision(action, detail)
    if (input.simulator) {
        return decision(StartupAction.OFFLINE, "Demo mode stays on this phone. Startup does not contact the PS5.")
    }
    val refused = lanRefusal(input.host, allowPublicLiteral = false)
    if (refused != null) return decision(StartupAction.OFFLINE, refused)
    if (!input.debuggerReachable) {
        return decision(
            StartupAction.WAIT_DEBUGGER,
            "ps5debug did not answer on port 744. Restart the PS5 with the autoloader that starts ps5debug before the game. This app will not load a substitute.",
        )
    }
    if (!input.residencePhone && !input.managerDetected) {
        return decision(
            StartupAction.WAIT_MANAGER,
            "Payload Manager did not answer. Leonida stays unloaded until it does. Nothing was launched.",
        )
    }
    val pid = input.foregroundPid
    val title = input.foregroundTitle
    val version = input.foregroundVersion
    if (pid == null || pid <= 0 || title.isNullOrBlank() || title != LeonidaBuild.TITLE) {
        return decision(
            StartupAction.WAIT_GAME,
            "Grand Theft Auto VI is not in the foreground. Startup continues when it is running. Nothing was launched.",
        )
    }
    if (version != LeonidaBuild.APP_VERSION) {
        return decision(
            StartupAction.WRONG_GAME,
            "The foreground game is not ${LeonidaBuild.TITLE} version ${LeonidaBuild.APP_VERSION}. Leonida was not launched.",
        )
    }
    if (input.menuCheckFailed) {
        return decision(StartupAction.WAIT_MENU, "The menu check did not finish. Leonida was not launched.")
    }
    if (input.menuIdentified && input.hookReady) {
        return decision(
            StartupAction.READY,
            "Menu signature matched and hook activity was observed. Leonida was not launched again. Unverified mods stay off.",
        )
    }
    if (input.menuIdentified || input.launchPid == pid) {
        return decision(
            StartupAction.WAIT_MENU,
            "Leonida is already loaded or was already started for this game. It will not be launched again.",
        )
    }
    if (!input.launchProfileAllowed) {
        return decision(StartupAction.WAIT_MENU, "This original has no reviewed launch adapter. Start it from your PS5 setup; another release will not be launched.")
    }
    if (!input.storyConfirmed) {
        return decision(
            StartupAction.ASK_STORY,
            "The game version matches, but story mode cannot be detected. Confirm once that you can control the character. Leonida is not launched before that.",
        )
    }
    val elfReady = if (input.residencePhone) {
        input.phoneFile
    } else {
        input.storedMatches == 1 || (input.storedMatches > 1 && input.storedSelected)
    }
    if (!elfReady) {
        val detail = if (!input.residencePhone && input.storedMatches > 1) {
            "More than one Leonida file is stored. Select one in Payloads. Nothing was launched."
        } else {
            "Leonida is not available to send. Import it, or store it in Payload Manager. Nothing was launched."
        }
        return decision(StartupAction.NEED_ELF, detail)
    }
    return decision(
        StartupAction.LAUNCH,
        "Checks passed. Launching Leonida once for this game session. Acceptance is not a loaded menu.",
    )
}
