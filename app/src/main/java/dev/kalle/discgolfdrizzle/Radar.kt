package dev.kalle.discgolfdrizzle

import kotlin.math.*

data class GridPoint(val east: Double, val north: Double)
object Projection {
    const val west = 126648.404
    const val north = 7771252.876
    const val pixelMetres = 2014.9581656
    // SWEREF 99 TM, GRS80 transverse Mercator; false easting 500 km, central meridian 15°.
    fun project(lat: Double, lon: Double): GridPoint {
        val a = 6378137.0; val f = 1 / 298.257222101; val e2 = f * (2 - f); val ep = e2 / (1 - e2)
        val p = Math.toRadians(lat); val l = Math.toRadians(lon - 15)
        val n = a / sqrt(1 - e2 * sin(p).pow(2)); val t = tan(p).pow(2); val c = ep * cos(p).pow(2); val aa = cos(p) * l
        val m = a * ((1 - e2 / 4 - 3 * e2.pow(2) / 64 - 5 * e2.pow(3) / 256) * p -
            (3 * e2 / 8 + 3 * e2.pow(2) / 32 + 45 * e2.pow(3) / 1024) * sin(2 * p) +
            (15 * e2.pow(2) / 256 + 45 * e2.pow(3) / 1024) * sin(4 * p) - 35 * e2.pow(3) / 3072 * sin(6 * p))
        return GridPoint(500000 + .9996 * n * (aa + (1-t+c)*aa.pow(3)/6 + (5-18*t+t*t+72*c-58*ep)*aa.pow(5)/120),
            .9996 * (m + n * tan(p) * (aa*aa/2 + (5-t+9*c+4*c*c)*aa.pow(4)/24 + (61-58*t+t*t+600*c-330*ep)*aa.pow(6)/720)))
    }
    fun pixel(p: GridPoint): Pair<Double, Double> = (p.east - west) / pixelMetres to (north - p.north) / pixelMetres
}
data class MaskFrame(val time: Long, val width: Int, val height: Int, val wet: BooleanArray, val valid: BooleanArray)
data class Motion(val label: String = uiText("Uncertain", "Osäkert"), val reason: String, val dx: Double? = null, val dy: Double? = null, val minutes: IntRange? = null)
object MotionEstimator {
    // Binary translation with overlap and consistency checks. Pixels are projected 2.015 km cells.
    // Live legacy PNG coverage is ambiguous; caller must not enable this without a verified valid mask.
    fun assess(frames: List<MaskFrame>, now: Long, targetX: Double, targetY: Double): Motion {
        fun unknown(s: String) = Motion(reason = s)
        if (frames.size < 3) return unknown(uiText("At least three comparable observations are needed.", "Minst tre jämförbara observationer behövs."))
        val fs = frames.takeLast(3); val f = fs.last()
        if (now - f.time !in 0..900) return unknown(uiText("Radar observations are old.", "Radarobservationerna är gamla."))
        if (fs.any { it.width != f.width || it.height != f.height || it.valid.size != f.width * f.height || it.wet.size != it.valid.size }) return unknown(uiText("Incomparable grids.", "Rutnäten är inte jämförbara."))
        if (fs.any { it.valid.count { v -> v }.toDouble() / it.valid.size < .95 }) return unknown(uiText("Regional coverage is incomplete.", "Den regionala täckningen är ofullständig."))
        if (fs.zipWithNext().any { (a,b) -> b.time-a.time !in 240..600 }) return unknown(uiText("Observation gaps are too large or irregular.", "Mellanrummen mellan observationerna är för stora eller oregelbundna."))
        val counts = fs.map { it.wet.count { v -> v } }
        if (counts.min() < 8) return unknown(uiText("Too few rain features to track; a dry point does not establish a clear region.", "För få regnområden att följa. En torr punkt betyder inte att hela området är torrt."))
        if (fs.any { q -> q.wet.indices.any { i -> q.wet[i] && (i % q.width < 10 || i % q.width >= q.width-10 || i / q.width < 10 || i / q.width >= q.height-10) } }) return unknown(uiText("Rain reaches the analysis boundary.", "Regnet når analysområdets gräns."))
        data class Match(val dx: Int, val dy: Int, val score: Double)
        fun match(a: MaskFrame, b: MaskFrame): Match {
            var best = Match(0,0,0.0)
            for (dy in -8..8) for (dx in -8..8) {
                var overlap = 0; var union = 0
                for (y in 9 until a.height-9) for (x in 9 until a.width-9) {
                    val av = a.wet[y*a.width+x]; val bv = b.wet[(y+dy)*a.width+x+dx]
                    if (av || bv) union++; if (av && bv) overlap++
                }
                val score = if (union > 0) overlap.toDouble()/union else 0.0
                if (score > best.score) best = Match(dx,dy,score)
            }
            return best
        }
        val ab = match(fs[0],fs[1]); val bc = match(fs[1],fs[2])
        if (min(ab.score,bc.score) < .65 || abs(bc.dx) == 8 || abs(bc.dy) == 8) return unknown(uiText("Rain is changing shape or has no coherent match.", "Regnet ändrar form eller går inte att följa entydigt."))
        val dt1 = (fs[1].time-fs[0].time)/60.0; val dt2 = (fs[2].time-fs[1].time)/60.0
        val vx = bc.dx/dt2; val vy = bc.dy/dt2
        if (hypot(vx-ab.dx/dt1,vy-ab.dy/dt1) > .18) return unknown(uiText("Observed motion disagrees between frames.", "Rörelsen skiljer sig mellan bilderna."))
        if (hypot(vx,vy) < .05) return unknown(uiText("Near-stationary rain; no arrival estimate.", "Nästan stillastående regn. Ankomsttiden kan inte uppskattas."))
        // Per-quadrant overlap must support the global translation; reject competing systems.
        for (qy in 0..1) for(qx in 0..1) {
            var wet = 0; var overlap = 0
            for (y in max(9,qy*f.height/2) until min(f.height-9,(qy+1)*f.height/2))
                for (x in max(9,qx*f.width/2) until min(f.width-9,(qx+1)*f.width/2)) {
                    if (fs[1].wet[y*f.width+x]) { wet++; if(f.wet[(y+bc.dy)*f.width+x+bc.dx]) overlap++ }
                }
            if (wet >= 8 && overlap.toDouble()/wet < .6) return unknown(uiText("Different rain areas have conflicting motion.", "Olika regnområden rör sig i motstridiga riktningar."))
        }
        if (counts[2] < counts[0]*.72 && counts[1] < counts[0] && counts[2] < counts[1]) return Motion(uiText("Weakening", "Avtar"), uiText("Tracked wet area is shrinking inside comparable coverage; app estimate.", "Regnområdet krymper inom jämförbar täckning enligt appens uppskattning."),vx,vy)
        var nearest = Double.MAX_VALUE; var closestY = 0.0; val arrivals = mutableListOf<Int>()
        for (minute in 0..60 step 5) {
            val corridor = 1.0 + minute * .035
            f.wet.indices.filter { f.wet[it] }.forEach { i ->
                val px = i%f.width + vx*minute; val py = i/f.width + vy*minute
                val dist = hypot(px-targetX,py-targetY)
                if (dist < nearest) { nearest = dist; closestY = py-targetY }
                if (dist <= corridor) arrivals.add(minute)
            }
        }
        if (arrivals.isNotEmpty()) return Motion(uiText("Approaching", "Närmar sig"), uiText("Coherent translated rain may intersect a widening target corridor within 60 min; app estimate.", "Ett sammanhängande regnområde kan enligt appens uppskattning nå den vidgade målzonen inom 60 minuter."),vx,vy, max(0,arrivals.min()-5)..min(60,arrivals.min()+10))
        if (nearest < 25) return Motion(if (closestY > 0) uiText("Passing south", "Passerar söderut") else uiText("Passing north", "Passerar norrut"), uiText("Observed track passes outside the target corridor; new showers remain possible. App estimate.", "Regnet passerar utanför målzonen enligt appens uppskattning. Nya skurar kan uppstå."),vx,vy)
        return unknown(uiText("Tracked rain stays remote; local arrival is uncertain.", "Regnet är fortfarande långt bort. Det är osäkert om det når platsen."))
    }
}
