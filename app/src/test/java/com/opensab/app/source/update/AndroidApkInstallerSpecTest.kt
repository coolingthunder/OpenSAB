package com.opensab.app.source.update

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidApkInstallerSpecTest {

    @Test
    fun buildsFileProviderAuthorityAndApkMimeSpec() {
        assertEquals("com.opensab.journal", ApkInstallerSpec.authority("com.opensab"))
        assertEquals("application/vnd.android.package-archive", ApkInstallerSpec.APK_MIME)
        assertEquals("package:com.opensab", ApkInstallerSpec.unknownSourcesPackageUri("com.opensab"))
    }
}
