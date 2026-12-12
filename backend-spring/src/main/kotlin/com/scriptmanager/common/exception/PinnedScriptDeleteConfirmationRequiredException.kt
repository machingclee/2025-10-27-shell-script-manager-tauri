package com.scriptmanager.common.exception

/**
 * Direct script delete found at least one pin and the user has not confirmed
 * that those pins should be removed with the script.
 *
 * Mapped to HTTP 428 so the frontend can show a confirmation dialog and retry.
 */
class PinnedScriptDeleteConfirmationRequiredException(
    scriptName: String,
    pinCount: Int,
) : RuntimeException(
    "\"$scriptName\" is pinned $pinCount ${if (pinCount == 1) "time" else "times"}. " +
        "Deleting it also removes those pins."
)
