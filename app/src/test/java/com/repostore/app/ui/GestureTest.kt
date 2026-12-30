package com.repostore.app.ui

import com.repostore.app.ui.navigation.*
import com.repostore.app.ui.screens.*
import org.junit.Assert.*
import org.junit.Test

class GestureTest {
    @Test fun transitionsOnlyRunBetweenDifferentStoreTabs() {
        for (from in Tab.entries) {
            for (to in Tab.entries) assertEquals(from!=to, switchingTabs(from.name,to.name))
            for (other in listOf(null,"detail","account","library","updates")) {
                assertFalse(switchingTabs(from.name,other))
                assertFalse(switchingTabs(other,from.name))
            }
        }
    }

    @Test fun recessShouldersAreTangentToTheBowl() {
        for (shoulder in listOf(10f,14f,18f)) {
            val curve = DockCurve(28f,shoulder)
            assertEquals(curve.radius+shoulder,kotlin.math.hypot(curve.halfWidth,shoulder),.001f)
            assertTrue(curve.halfWidth > 34f)
            assertTrue(curve.angle in 0f..45f)
        }
    }

    @Test fun horizontalSpringOvershootsAndReturnsWithoutChangingSelection() {
        for (distance in 1..3) {
            val spec=com.repostore.app.ui.theme.dockSpring(distance.toFloat())
            val spring=androidx.compose.animation.core.FloatSpringSpec(spec.dampingRatio,spec.stiffness,.002f)
            val positions=(0..500 step 5).map {
                dockVisualPosition(spring.getValueFromNanos(it*1_000_000L,3f-distance,3f,0f))
            }
            assertTrue(positions.max()>3.03f)
            assertTrue(positions.max()<3.10f)
            assertEquals(3f,positions.last(),.002f)
        }
        assertTrue(dockVisualPosition(-.15f)<0f)
        assertEquals(1.5f,dockVisualPosition(1.5f),0f)
    }

    @Test fun browserWindowExpandsFromTappedBoundsToFullScreen() {
        val start=androidx.compose.ui.geometry.Rect(20f,180f,380f,480f)
        val screen=androidx.compose.ui.geometry.Size(400f,900f)
        assertEquals(start,windowBounds(start,screen,0f))
        assertEquals(androidx.compose.ui.geometry.Rect(10f,90f,390f,690f),windowBounds(start,screen,.5f))
        assertEquals(androidx.compose.ui.geometry.Rect(0f,0f,400f,900f),windowBounds(start,screen,1f))
    }

    @Test fun featuredWindowsNeverPadTheRealFeed() {
        val rows=(1..5).map { Listing("Site $it","Description $it","https://example.org/$it") }
        for (n in 0..5) assertEquals(rows.take(minOf(n,3)),featuredWindows(rows.take(n)))
    }

    @Test fun bootOnlyOnFirstFreshLaunch() {
        val gate = ColdStartGate()
        assertTrue(gate.claim(false))
        assertFalse(gate.claim(true))
        assertFalse(gate.claim(false))
        val restored = ColdStartGate()
        assertFalse(restored.claim(true))
        assertFalse(restored.claim(false))
    }

    @Test fun tearPulsesStayGentleAtAllSpeeds() {
        for (speed in listOf(0f,.5f,1f,2f)) {
            val tick = tearAmplitude(false,speed)
            val snap = tearAmplitude(true,speed)
            assertTrue(tick in .18f.. .28f)
            assertTrue(snap > tick && snap <= .34f)
        }
    }

    @Test fun promotingEitherStripPreservesOrderOfRemainingTickets() {
        val start = intArrayOf(0,1,2)
        assertArrayEquals(intArrayOf(1,0,2),promoteTicket(start,1))
        assertArrayEquals(intArrayOf(2,0,1),promoteTicket(start,2))
        assertArrayEquals(intArrayOf(0,1,2),start)
    }

    @Test fun promotingRepeatedlyKeepsThreeDistinctPicks() {
        var order=intArrayOf(0,1,2)
        repeat(100) { i ->
            val depth=1+i%2
            val target=order[depth]
            order=promoteTicket(order,depth)
            assertEquals(target,order.first())
            assertEquals(listOf(0,1,2),order.sorted())
        }
    }

    @Test fun stripButtonsMeetBetweenVisibleLabels() {
        val target=com.repostore.app.ui.theme.Touch.value
        val strip=StripHeight.value
        assertEquals(48f,target,0f)
        assertEquals(28f,strip,0f)
        val firstTop=target-strip
        val frontTop=target+strip
        assertTrue(firstTop>=0f && firstTop+strip/2<target)
        assertTrue(frontTop-strip/2>target && frontTop<2*target)
        assertTrue(2*target-frontTop<=com.repostore.app.ui.theme.Large.value)
    }

    @Test fun accountMorphStartsAtAvatarAndFillsScreen() {
        val size=androidx.compose.ui.geometry.Size(360f,800f)
        val screen=androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero,size)
        for(x in listOf(40f,320f)) {
            val center=androidx.compose.ui.geometry.Offset(x,65f)
            val start=androidx.compose.ui.geometry.Rect(center,24f)
            assertEquals(start,accountBounds(center,24f,size,0f))
            val middle=accountBounds(center,24f,size,.5f)
            assertTrue(middle.contains(center) && middle.width>start.width && middle.height<screen.height)
            assertEquals(screen,accountBounds(center,24f,size,1f))
        }
    }

    @Test fun onlyDownwardDragsTear() {
        assertTrue(downwardPull(-2f, 10f))
        assertFalse(downwardPull(2f, -10f))
        assertFalse(downwardPull(20f, 10f))
        assertFalse(downwardPull(-20f, 10f))
    }

    @Test fun lastDashIsReservedForTheThreshold() {
        assertEquals(0, brokenDashes(-1f))
        assertEquals(Dashes / 2, brokenDashes(.5f))
        assertEquals(Dashes - 1, brokenDashes(95f/96))
        assertEquals(Dashes, brokenDashes(1f))
        assertEquals(Dashes, brokenDashes(2f))
    }

    @Test fun fastFlickCommitsOnceEvenWhenLastSampleIsTheRelease() {
        for (samples in listOf(listOf(170f), listOf(40f, 96f), listOf(150f, 180f, 0f, 140f))) {
            val pull = TicketPull(96f, calm=false)
            assertEquals(1, samples.count { pull.advance(it) })
            assertEquals(1f, pull.progress, 0f)
        }
    }

    @Test fun partialPullsCanRetreatWithoutCommitting() {
        val partial = TicketPull(96f, calm=false)
        for (distance in listOf(10f, 95.9f, 68f, 12f, 0f, -10f)) {
            assertFalse(partial.advance(distance))
        }
        assertEquals(0f, partial.progress, 0f)
        assertFalse(partial.committed)
        assertTrue(TicketPull(96f, calm=false).advance(96f))
    }

    @Test fun calmPullOpensOnce() {
        val pull = TicketPull(96f, calm=true)
        assertFalse(pull.advance(0f))
        assertTrue(pull.advance(12f))
        assertFalse(pull.advance(110f))
    }

    @Test fun invalidSizesAndDistancesAreIgnored() {
        for (bad in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0f, dashPitch(bad, 40f, 8f), 0f)
            assertEquals(0f, dashPitch(200f, bad, 8f), 0f)
            assertEquals(0f, dashPitch(200f, 40f, bad), 0f)
            assertFalse(TicketPull(bad, calm=false).advance(100f))
            assertFalse(TicketPull(96f, calm=false).advance(bad))
        }
        assertEquals(0f, dashPitch(16f, 40f, 8f), 0f)
        assertEquals(0f, dashPitch(10f, 40f, 8f), 0f)
        assertEquals(10f, dashPitch(240f, 40f, 8f), 0f)
    }

    @Test fun everyPartialMeshKeepsAllUntornVerticesFixed() {
        val mesh = PaperMesh()
        val width = 360f
        val height = 120f
        for (left in listOf(true, false)) for (count in 0..Dashes) {
            mesh.update(width, height, count, left, 64f)
            val vertices = mesh.vertices
            for (row in 0..Paper.rows) for (col in 0..Paper.columns) {
                val k = 2*(row*(Paper.columns+1)+col)
                val distance = if (left) col else Paper.columns-col
                val x = col*15f
                val y = row*20f
                if (col > 0) assertTrue(vertices[k] > vertices[k-2])
                if (distance >= count) {
                    assertEquals(x, vertices[k], .0001f)
                    assertEquals(y, vertices[k+1], .0001f)
                } else {
                    val t = (count-distance).toDouble()/count
                    assertEquals(y+64f*Math.pow(t,1.6).toFloat(), vertices[k+1], .001f)
                    assertTrue(if (left) vertices[k] > x else vertices[k] < x)
                }
            }
        }
    }

    @Test fun meshMirrorsBothEdgesAndClosesAtRest() {
        val left = PaperMesh()
        val right = PaperMesh()
        for (lift in listOf(0f, -6f, 32f, 75f)) {
            left.update(384f, 96f, 13, true, lift)
            right.update(384f, 96f, 13, false, lift)
            for (i in 0..Dashes) {
                val j = Dashes-i
                assertEquals(384f, left.vertices[2*i]+right.vertices[2*j], .001f)
                assertEquals(left.vertices[2*i+1], right.vertices[2*j+1], .001f)
                if (lift == 0f) assertEquals(0f, left.vertices[2*i+1], 0f)
            }
        }
    }

    @Test fun bridgesSnapInOrderAndStayBrokenOnReversal() {
        val pull = TicketPull(Paper.threshold, false)
        for (step in 1 until Dashes) {
            val threshold = step * Paper.bridgeStrength
            pull.advance(threshold - .01f)
            val before = pull.lift
            assertEquals(step-1, pull.snapped)
            assertFalse(pull.advance(threshold))
            assertEquals(step, pull.snapped)
            assertTrue(pull.lift > before + 1f)
            assertFalse(pull.advance(0f))
            assertEquals(step, pull.snapped)
            assertEquals(0f, pull.lift, 0f)
        }
        assertTrue(pull.advance(Paper.threshold))
        assertFalse(pull.advance(Paper.threshold*2))
    }

    @Test fun fastFlickQueuesEveryPerforationAndOneFinalSnap() {
        val feedback = TearFeedback()
        feedback.advance(Dashes)
        repeat(Dashes-1) { assertEquals(TearPulse.Bridge,feedback.next()) }
        assertEquals(TearPulse.Final,feedback.next())
        feedback.advance(Dashes)
        assertNull(feedback.next())
    }

    @Test fun aPartialTearDoesNotRepeatTicksWhenHeldOrPulledBack() {
        val feedback = TearFeedback()
        feedback.advance(3)
        assertEquals(TearPulse.Bridge,feedback.next())
        feedback.advance(6)
        repeat(5) { assertEquals(TearPulse.Bridge,feedback.next()) }
        feedback.advance(2)
        feedback.advance(6)
        assertNull(feedback.next())
        feedback.advance(7)
        assertEquals(TearPulse.Bridge,feedback.next())
        assertNull(feedback.next())
    }

    @Test fun freeFallUsesVelocityAndDragAndIsFrameRateIndependent() {
        val slow = PaperFlight(0f,0f,true)
        val fast = PaperFlight(300f,800f,false)
        val highRefresh = PaperFlight(300f,800f,false)
        repeat(30) { slow.step(1f/60f); fast.step(1f/60f) }
        repeat(60) { highRefresh.step(1f/120f) }
        assertTrue(slow.y > 0f && fast.y > slow.y)
        assertTrue(fast.x > 0f && fast.x < 150f)
        assertTrue(slow.angle < 0f && fast.angle > 0f)
        assertTrue(fast.bend < .05f)
        assertEquals(fast.y, highRefresh.y, .01f)
        assertEquals(fast.x, highRefresh.x, .01f)
        assertEquals(fast.angle, highRefresh.angle, .01f)
    }

    @Test fun horizontalSlopStartsSlideWithoutWaiting() {
        assertFalse(startsSlide(8f, 0f, 8f))
        assertFalse(startsSlide(9f, 15f, 8f))
        assertTrue(startsSlide(9f, 1f, 8f))
        assertTrue(startsSlide(-9f, 1f, 8f))
    }

    @Test fun slideCanStartAnywhereAndKeepTheOriginalGrip() {
        for (index in 0..3) {
            val center = 40f + index * 80f
            assertEquals(index.toFloat(), slideStart(0, center, 80f, false), 0f)
            assertEquals(index.toFloat(), slideStart(0, 320f-center, 80f, true), 0f)
        }
        assertEquals(1f, slideStart(1, 95f, 80f, false), 0f)
        val start = slideStart(0, 210f, 80f, false)
        assertEquals(2.375f, dockPosition(start, 20f, 80f, false), 0f)
    }

    @Test fun edgeTravelDoesNotRepeatCrossings() {
        val slots = listOf(0f, 45f, 125f, 205f, 250f, 350f, 550f)
            .map { nearestTab(dockPosition(0f, it, 80f, false)) }
        assertEquals(listOf(0, 1, 2, 3, 3, 3, 3), slots)
        assertEquals(3, slots.zipWithNext().count { (a, b) -> a != b })
    }

    @Test fun pillTracksPixelsAndMirrorsForRtl() {
        assertEquals(1.25f, dockPosition(1f, 20f, 80f, false), 0f)
        assertEquals(.75f, dockPosition(1f, 20f, 80f, true), 0f)
        assertEquals(0f, dockPosition(1f, -500f, 80f, false), 0f)
        assertEquals(3f, dockPosition(1f, 500f, 80f, false), 0f)
    }

    @Test fun releaseVelocityUsesSlotsPerSecond() {
        assertEquals(2f, dockVelocity(160f, 80f, false), 0f)
        assertEquals(-2f, dockVelocity(160f, 80f, true), 0f)
        assertEquals(0f, dockVelocity(160f, 0f, false), 0f)
        assertEquals(8f, dockVelocity(5000f, 80f, false), 0f)
    }

    @Test fun dockBlendsOnlyAdjacentSlots() {
        assertEquals(1f, tabBlend(0f, 0), 0f)
        assertEquals(.75f, tabBlend(1.25f, 1), 0f)
        assertEquals(.25f, tabBlend(1.25f, 2), 0f)
        assertEquals(0f, tabBlend(1.25f, 3), 0f)
        assertEquals(1f, tabBlend(3f, 3), 0f)
    }

    @Test fun nearestSlotWinsAtRelease() {
        assertEquals(0, nearestTab(.49f))
        assertEquals(1, nearestTab(.5f))
        assertEquals(2, nearestTab(2.45f))
        assertEquals(3, nearestTab(2.6f))
    }
}
