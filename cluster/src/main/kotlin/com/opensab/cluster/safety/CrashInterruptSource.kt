package com.opensab.cluster.safety

import com.opensab.cluster.InterruptSource
import com.opensab.cluster.PageProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Highest-priority [InterruptSource] that claims the cluster whenever [CrashAlertController] is
 * not [CrashAlertState.Idle].
 */
class CrashInterruptSource(
    private val controller: CrashAlertController,
    pageFactory: () -> PageProvider = { CrashCountdownPageProvider(controller) },
) : InterruptSource {

    private val page: PageProvider by lazy(pageFactory)

    override val interrupting: Flow<PageProvider?> = controller.state.map { state ->
        if (state is CrashAlertState.Idle) null else page
    }
}
