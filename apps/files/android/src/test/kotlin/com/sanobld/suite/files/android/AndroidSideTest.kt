package com.sanobld.suite.files.android

import android.Manifest
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.sanobld.suite.files.VolumeKind
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.hasFileAccess
import com.sanobld.suite.files.loadPicture
import com.sanobld.suite.files.volumes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidSideTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun declaresWhatAFileManagerNeeds() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.MANAGE_EXTERNAL_STORAGE in asked)
        assertTrue(Manifest.permission.REQUEST_INSTALL_PACKAGES in asked)
    }

    @Test
    fun startsByAskingForAccessAndSeesTheStorage() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("shared")
        hasFileAccess() // must not throw before the person answered
        assertEquals(VolumeKind.Internal, volumes().first().kind)
    }

    /** A file is lent to other apps through the provider: a missing path would stop the app at "share". */
    @Test
    fun aFileCanBeLent() {
        val file = File(context.filesDir, "a.txt").apply { writeText("a") }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        assertEquals("content", uri.scheme)
        @Suppress("DEPRECATION")
        val shared = File(Environment.getExternalStorageDirectory(), "b.pdf")
        assertNotNull(FileProvider.getUriForFile(context, context.packageName + ".files", shared))
    }

    @Test
    fun picturesAreReadSmall() {
        val file = File(context.filesDir, "p.png")
        Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, file.outputStream())
        val picture = loadPicture(file.path, Kind.Image, 200)!!
        assertTrue("${picture.width}", picture.width in 200..400)
    }

    /** The filters of the manifest are what lets this app be chosen for a file, a folder or a picker. */
    @Test
    fun otherAppsCanAskForIt() {
        fun answers(intent: Intent) = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .any { it.activityInfo.packageName == context.packageName }
        fun view(type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://other/1"), type)
        for (type in listOf("application/pdf", "image/jpeg", "video/mp4", "audio/mpeg", "text/plain", "application/zip", "application/vnd.oasis.opendocument.text")) {
            assertTrue(type, answers(view(type)))
        }
        assertTrue(answers(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://docs/1"), "vnd.android.document/directory")))
        assertTrue(answers(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)))
        assertTrue(answers(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")))
        // Not something it could show: the old binary format of Word
        assertFalse(answers(view("application/msword")))
    }
}
