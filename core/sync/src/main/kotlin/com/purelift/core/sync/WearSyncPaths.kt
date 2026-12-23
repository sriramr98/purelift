package com.purelift.core.sync

object WearSyncPaths {
    const val ROUTINES = "/purelift/routines"
    const val QUICK_EXERCISES = "/purelift/exercises/quick"
    const val ACTIVE_SESSION = "/purelift/active_session"
    const val SUMMARY = "/purelift/summary"
    const val COMPLETED_PREFIX = "/purelift/completed/"
    const val ACK_PREFIX = "/purelift/ack/"

    const val CMD_COMPLETE_SET = "/purelift/cmd/complete_set"
    const val CMD_UPDATE_SET = "/purelift/cmd/update_set"
    const val CMD_ADD_EXERCISE = "/purelift/cmd/add_exercise"
    const val CMD_REST_TIMER = "/purelift/cmd/rest_timer"
    const val CMD_FINISH_WORKOUT = "/purelift/cmd/finish_workout"
    const val CMD_HR_LIVE = "/purelift/cmd/hr_live"
    const val CMD_REQUEST_SYNC = "/purelift/cmd/request_sync"

    const val KEY_PAYLOAD = "payload_json"
    const val KEY_UPDATED_AT = "updated_at"
}
