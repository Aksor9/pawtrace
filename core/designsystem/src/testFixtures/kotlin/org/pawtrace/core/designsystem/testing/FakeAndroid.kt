package org.pawtrace.core.designsystem.testing

import android.app.Activity
import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.app.ActivityOptionsCompat

/** Answers at once to the requests for permissions, and comes back at once from the settings of the phone. */
class FakeAndroid : ActivityResultRegistryOwner {
    var allows = true

    /** The permissions of each request. */
    val asked = mutableListOf<Set<String>>()

    /** The actions of the settings. */
    val opened = mutableListOf<String>()

    override val activityResultRegistry =
        object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                val answer: Any =
                    if (input is Intent) {
                        opened += input.action.orEmpty()
                        ActivityResult(Activity.RESULT_OK, null)
                    } else if (contract is RequestPermission) {
                        asked += setOf(input as String)
                        allows
                    } else {
                        val permissions = (input as Array<*>).filterIsInstance<String>().toSet()
                        asked += permissions
                        permissions.associateWith { allows }
                    }
                dispatchResult(requestCode, answer)
            }
        }
}
