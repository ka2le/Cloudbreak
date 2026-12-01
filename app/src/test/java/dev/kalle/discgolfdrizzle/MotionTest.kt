package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    private fun frame(t:Long,x:Int,y:Int=35,w:Int=10,h:Int=10): MaskFrame {
        val wet=BooleanArray(80*80); for(yy in y until y+h) for(xx in x until x+w) wet[yy*80+xx]=true
        return MaskFrame(t,80,80,wet,BooleanArray(80*80){true})
    }
    private fun east()=listOf(frame(0,20),frame(300,23),frame(600,26))
    @Test fun coherentEastwardRainApproaches() { val m=MotionEstimator.assess(east(),600,60.0,40.0); assertEquals("Approaching",m.label); assertNotNull(m.minutes); assertTrue(m.dx!!>0) }
    @Test fun coherentTrackPassesSouth() { val m=MotionEstimator.assess(east(),600,60.0,20.0); assertEquals("Passing south",m.label); assertNull(m.minutes) }
    @Test fun stationaryDoesNotGenerateEta() { val m=MotionEstimator.assess(listOf(frame(0,20),frame(300,20),frame(600,20)),600,60.0,40.0); assertEquals("Uncertain",m.label); assertNull(m.minutes) }
    @Test fun shrinkingTrackedRainWeakens() { val m=MotionEstimator.assess(listOf(frame(0,20,w=10,h=10),frame(300,23,w=9,h=9),frame(600,26,w=8,h=8)),600,60.0,40.0); assertEquals("Weakening",m.label) }
    @Test fun staleOrInsufficientObservationsAreUncertain() { assertEquals("Uncertain",MotionEstimator.assess(east(),2000,60.0,40.0).label); assertEquals("Uncertain",MotionEstimator.assess(east().take(1),600,60.0,40.0).label) }
    @Test fun lostCoverageDoesNotMeanWeakening() { val fs=east().toMutableList(); fs[2]=fs[2].copy(valid=BooleanArray(6400)); assertEquals("Uncertain",MotionEstimator.assess(fs,600,60.0,40.0).label) }
    @Test fun irregularLongGapRejected() { val fs=east().toMutableList(); fs[2]=fs[2].copy(time=1500); assertEquals("Uncertain",MotionEstimator.assess(fs,1500,60.0,40.0).label) }
    @Test fun cropExitDoesNotMeanDisappearance() { assertEquals("Uncertain",MotionEstimator.assess(listOf(frame(0,55),frame(300,60),frame(600,65)),600,50.0,40.0).label) }
    @Test fun conflictingAreasAreUncertain() {
        val frames=(0..2).map { i ->
            val a=frame(i*300L,20+i*3,y=20); val b=frame(i*300L,50-i*3,y=50)
            a.copy(wet=BooleanArray(6400){a.wet[it] || b.wet[it]})
        }
        assertEquals("Uncertain",MotionEstimator.assess(frames,600,60.0,40.0).label)
    }
}
