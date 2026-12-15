@file:JsModule("firebase/firestore")
@file:JsNonModule

package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.firestore.externals.Firestore
import kotlin.js.Promise

internal external fun waitForPendingWrites(firestore: Firestore): Promise<Unit>
