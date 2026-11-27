package app.aaps.kusi.testapp

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri

/**
 * KUSI: test app. Turns Firebase collection off before MainApp.onCreate runs.
 *
 * Android creates the content providers of an app before it calls Application.onCreate. MainApp calls
 * FabricPrivacyImpl.start() early in onCreate, and that turns analytics and crash reports off when the system property
 * "disableFirebase" is true (the switch the unit tests use). The stored "enable_fabric2" is only written off later, by
 * [KusiTestInterlock], so without this the very first start would turn collection on. The test build also has a dummy
 * Firebase project, so nothing could be delivered anyway.
 */
class KusiTestEarlyInit : ContentProvider() {

    override fun onCreate(): Boolean {
        System.setProperty(DISABLE_FIREBASE, "true")
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {

        const val DISABLE_FIREBASE = "disableFirebase"
    }
}
