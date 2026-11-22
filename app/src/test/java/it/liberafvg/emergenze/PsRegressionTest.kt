package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Parsers
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Regressione: ogni dipartimento analizzato deve corrispondere al JSON grezzo (caso San Vito al Tagliamento, 18/11 01:10). */
class PsRegressionTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)

    @Test fun ogniDipartimentoCorrispondeAlGrezzo() {
        for (f in listOf("tempiAttesaPs.json", "tempiAttesaPs_20261118_0110.json")) {
            val json = fixture(f)
            val parsed = Parsers.parsePs(json).list.associateBy { it.id }
            val root = JSONObject(json)
            var n = 0
            val az = root.getJSONArray("aziende")
            for (i in 0 until az.length()) {
                val pss = az.getJSONObject(i).getJSONArray("prontoSoccorsi")
                for (j in 0 until pss.length()) {
                    val deps = pss.getJSONObject(j).getJSONArray("dipartimenti")
                    for (k in 0 until deps.length()) {
                        val d = deps.getJSONObject(k)
                        val p = parsed.getValue(d.getLong("id").toString())
                        assertEquals(d.getString("descrizione"), p.name)
                        assertEquals("$f ${p.name}", d.getInt("numeroPazienti"), p.totalPatients)
                        val cc = d.getJSONArray("codiciColore")
                        for (c in 0 until cc.length()) {
                            val o = cc.getJSONObject(c)
                            val sp = o.getJSONObject("situazionePazienti")
                            val pc = p.codes.first { it.name == o.getString("descrizione") }
                            assertEquals("$f ${p.name} ${pc.name}", sp.getInt("numeroPazienti"), pc.total)
                            assertEquals(sp.getInt("numeroPazientiInVisita"), pc.inVisit)
                            assertEquals(sp.getInt("numeroPazientiInAttesa"), pc.waiting)
                            assertEquals(sp.getString("mediaAttesa"), pc.avgWait)
                        }
                        n++
                    }
                }
            }
            assertEquals(parsed.size, n)
        }
    }

    @Test fun sanVito() {
        val sv = Parsers.parsePs(fixture("tempiAttesaPs_20261118_0110.json")).list.first { it.id == "68693" }
        assertEquals("Pronto Soccorso San Vito al Tagliamento", sv.name)
        assertEquals(7, sv.totalPatients)
        assertEquals(listOf(1, 1, 5, 0, 0), sv.codes.map { it.total })
        assertEquals(listOf(1, 1, 5, 0, 0), sv.codes.map { it.inVisit })
        assertEquals(0, sv.waiting)
        assertEquals(listOf("00:11", "00:24", "01:26"), sv.codes.take(3).map { it.avgWait })
    }
}
