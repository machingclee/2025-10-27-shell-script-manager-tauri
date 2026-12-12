package com.scriptmanager.common.exception

/**
 * Raised when Cmd+Z / Cmd+Y is pressed with an empty stack.
 *
 * `GlobalExceptionHandler` maps it to HTTP 409 so the frontend can treat it as
 * a quiet no-op (see `silentStatuses` in `httpBaseQuery.ts`) instead of popping
 * a destructive toast.
 */
class HistoryEmptyException(message: String) : RuntimeException(message)
