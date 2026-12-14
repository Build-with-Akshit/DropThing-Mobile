package com.example

import com.example.data.model.FolderContentsResponse
import com.example.data.model.MyFoldersResponse
import com.example.data.model.SingleFolderResponse
import com.example.data.network.LenientBooleanAdapter
import com.example.data.network.LenientLongAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LenientJsonAdaptersTest {

    private val moshi = Moshi.Builder()
        .add(LenientLongAdapter())
        .add(LenientBooleanAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun parsesQuickDropWithNumericBooleanFlagAndStringBigInt() {
        val json = """
            {
              "folder": {
                "id": "f1",
                "code": "4829",
                "name": "Quick",
                "is_temporary": 1,
                "expires_at": "2026-12-15T12:00:00.000Z",
                "time_left_seconds": "86399"
              }
            }
        """.trimIndent()

        val parsed = moshi.adapter(SingleFolderResponse::class.java).fromJson(json)!!
        assertEquals("f1", parsed.folder.id)
        assertEquals(true, parsed.folder.isTemporary)
        assertEquals(86399L, parsed.folder.timeLeftSeconds)
        assertNull(parsed.folder.isOwner)
    }

    @Test
    fun parsesPermanentFolderWithNullExpiryAndMixedItemFileSizes() {
        val json = """
            {
              "folder": {
                "id": "f2",
                "code": "DOCS",
                "name": "My Docs",
                "is_temporary": false,
                "expires_at": null,
                "time_left_seconds": null,
                "is_owner": true
              },
              "items": [
                {
                  "id": "i1",
                  "folder_id": "f2",
                  "item_type": "file",
                  "file_name": "report.pdf",
                  "file_size": "1048576",
                  "mime_type": "application/pdf",
                  "category": "document"
                },
                {
                  "id": "i2",
                  "folder_id": "f2",
                  "item_type": "file",
                  "file_name": "photo.jpg",
                  "file_size": 204800,
                  "mime_type": "image/jpeg",
                  "category": "image"
                }
              ]
            }
        """.trimIndent()

        val parsed = moshi.adapter(FolderContentsResponse::class.java).fromJson(json)!!
        assertEquals(false, parsed.folder.isTemporary)
        assertNull(parsed.folder.expiresAt)
        assertNull(parsed.folder.timeLeftSeconds)
        assertEquals(true, parsed.folder.isOwner)
        assertEquals(1048576L, parsed.items[0].fileSize)
        assertEquals(204800L, parsed.items[1].fileSize)
    }

    @Test
    fun parsesMyFoldersWithZeroAndOneAndMissingOptionalFields() {
        val json = """
            {
              "folders": [
                {
                  "id": "p1",
                  "code": "WORK",
                  "name": "Work",
                  "is_temporary": 0,
                  "item_count": "5",
                  "total_size_bytes": "9876543210"
                }
              ]
            }
        """.trimIndent()

        val parsed = moshi.adapter(MyFoldersResponse::class.java).fromJson(json)!!
        assertEquals(1, parsed.folders.size)
        assertFalse(parsed.folders[0].isTemporary!!)
        assertEquals(5L, parsed.folders[0].itemCount)
        assertEquals(9876543210L, parsed.folders[0].totalSizeBytes)
        assertNull(parsed.folders[0].expiresAt)
        assertTrue(parsed.folders[0].isOwner == null)
    }
}
