package com.tsumugi.app.data.extensions

import kotlinx.coroutines.Job
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

class ExtensionRuntimeTest {
    @Test fun extensionCanCancelWebViewJobWithDefaultCause() {
        // JVM signature used by precompiled extensions, independent of our Kotlin compiler.
        val job = Job()
        val cancel = Job::class.java.getDeclaredMethod(
            "cancel\$default", Job::class.java, CancellationException::class.java,
            Int::class.javaPrimitiveType, Any::class.java
        )
        cancel.invoke(null, job, null, 1, null)
        assertTrue(job.isCancelled)
    }
}
