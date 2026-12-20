package app.eddy.browser

import app.eddy.browser.biotech.WelchTable
import app.eddy.browser.biotech.OmicsSuiteEngine
import app.eddy.browser.biotech.OmicsLabMode
import org.junit.Assert.*
import org.junit.Test

class WelchTest {
    @Test fun matchesScipy() {
        // Fixed reference values generated with scipy.stats.t.sf and t.ppf.
        val row0 = WelchTable.compute(WelchTable.HEADER + "\nG,4,7,1.2,1.8,5,9").single()
        assertEquals(0.0031623513459635667,row0.p,1e-10)
        assertEquals(11.36842105263158,row0.df,1e-9)
        assertEquals(1.2352213683944482,row0.low,1e-7)
        val row1 = WelchTable.compute(WelchTable.HEADER + "\nG,8,7.7,1.2,0,6,3").single()
        assertEquals(0.5670671579848869,row1.p,1e-10)
        assertEquals(5.0,row1.df,1e-9)
        assertEquals(-1.5593227678751809,row1.low,1e-7)
        val row2 = WelchTable.compute(WelchTable.HEADER + "\nG,5,5,0.3,0.3,4,4").single()
        assertEquals(1.0,row2.p,1e-10)
        assertEquals(6.0,row2.df,1e-9)
        assertEquals(-0.5190683888731027,row2.low,1e-7)
    }

    @Test fun invalidRowsDoNotRun() {
        for (text in listOf("G,1,2,0.4","G,1,2,0,0,6,4","G,NaN,2,1,1,6,4","G,1,2,1,1,1,4",
            "G,1,2,1,1,4,4\nG,1,2,1,1,4,4")) {
            assertTrue(runCatching { WelchTable.compute(WelchTable.HEADER + "\n"+text) }.isFailure)
        }
        for (mode in OmicsLabMode.entries) assertTrue(OmicsSuiteEngine.runLab(mode,"").isFailure)
        assertTrue(runCatching { OmicsSuiteEngine.benjaminiHochberg(doubleArrayOf(2.0)) }.isFailure)
    }
}
