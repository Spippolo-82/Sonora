package projectcommon.net

import kotlin.concurrent.Volatile

/** Whether the device is on a metered network (mobile data). A shell that can tell sets [metered]. */
object NetworkMetering {
    @Volatile
    var metered: () -> Boolean = { false }
}
