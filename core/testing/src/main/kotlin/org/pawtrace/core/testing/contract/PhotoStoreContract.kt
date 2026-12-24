package org.pawtrace.core.testing.contract

import org.pawtrace.core.common.AppError
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

public val PhotoStoreContract: PortContract<PhotoBench> =
    PortContract {
        case("each photo is a copy of its own") { bench ->
            val one = bench.photos.add(bench.picture).assertOk()
            val other = bench.photos.add(bench.picture).assertOk()
            assertEquals(3, setOf(one, other, bench.picture).size)
            assertEquals(listOf(true, true), listOf(one, other).map(bench::exists))
        }
        case("what is not a picture is not added") { bench ->
            bench.photos.add(bench.text).assertFails(AppError.PictureUnreadable)
            bench.photos.add("${bench.picture}.gone").assertFails(AppError.PictureUnreadable)
        }
        case("only the photos in use stay") { bench ->
            // There is nothing to delete yet, not even the place where they are.
            bench.photos.keepOnly(emptySet()).assertOk()
            val used = bench.photos.add(bench.picture).assertOk()
            val unused = bench.photos.add(bench.picture).assertOk()
            assertNotEquals(used, unused)
            bench.photos.keepOnly(setOf(used, "file:///of/another/time.jpg")).assertOk()
            assertEquals(listOf(true, false), listOf(used, unused).map(bench::exists))
        }
    }
