@file:JsModule("firebase/functions")
@file:JsNonModule

package org.gmautostop.hitchlogmp.console.chronicles

import kotlin.js.Json
import kotlin.js.Promise

internal external interface FirebaseFunctions
internal external interface CallableResult { val data: dynamic }

internal external fun getFunctions(app: dynamic, regionOrCustomDomain: String): FirebaseFunctions
internal external fun httpsCallable(functions: FirebaseFunctions, name: String): (Json) -> Promise<CallableResult>
