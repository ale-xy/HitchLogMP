package org.gmautostop.hitchlogmp.console.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import react.useEffect
import react.useState

/**
 * Bridge from the Kotlin state layer to React: re-renders the component on every new value.
 * The collecting coroutine is cancelled when the component unmounts or [flow] changes.
 */
fun <T> useStateFlow(flow: StateFlow<T>): T {
    val (value, setValue) = useState(flow.value)
    useEffect(flow) {
        flow.collect { setValue(it) }
    }
    return value
}

/** Like [useStateFlow] for a cold flow: [initial] until the first value; re-collects when [key] changes. */
fun <T> useFlow(key: Any?, initial: T, flow: () -> Flow<T>): T {
    val (value, setValue) = useState(initial)
    useEffect(key) {
        flow().collect { setValue(it) }
    }
    return value
}
