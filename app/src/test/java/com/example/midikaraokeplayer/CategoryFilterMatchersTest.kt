package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.CategoryFilterMatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying Option D: Instant Genre & Decade Filter Chips matching logic.
 */
class CategoryFilterMatchersTest {

    @Test
    fun testOpmMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("opm", "ang huling el bimbo", "eraserheads"))
        assertTrue(CategoryFilterMatchers.matchesCategory("opm", "harana", "parokya ni edgar"))
        assertTrue(CategoryFilterMatchers.matchesCategory("opm", "maging sino ka man", "rey valera"))
        assertTrue(CategoryFilterMatchers.matchesCategory("opm", "sana maulit muli", "gary valenciano"))
        assertFalse(CategoryFilterMatchers.matchesCategory("opm", "smells like teen spirit", "nirvana"))
    }

    @Test
    fun testRock90sMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("rock90s", "smells like teen spirit", "nirvana"))
        assertTrue(CategoryFilterMatchers.matchesCategory("rock90s", "wonderwall", "oasis"))
        assertTrue(CategoryFilterMatchers.matchesCategory("rock90s", "basket case", "green day"))
        assertTrue(CategoryFilterMatchers.matchesCategory("rock90s", "alive", "pearl jam"))
        assertTrue(CategoryFilterMatchers.matchesCategory("rock", "creep", "radiohead"))
        assertFalse(CategoryFilterMatchers.matchesCategory("rock90s", "dancing queen", "abba"))
    }

    @Test
    fun testHugotMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("hugot", "all out of love", "air supply"))
        assertTrue(CategoryFilterMatchers.matchesCategory("hugot", "my love", "westlife"))
        assertTrue(CategoryFilterMatchers.matchesCategory("hugot", "broken heart", "unknown"))
        assertTrue(CategoryFilterMatchers.matchesCategory("love", "tears in heaven", "eric clapton"))
        assertFalse(CategoryFilterMatchers.matchesCategory("hugot", "gangnam style", "psy"))
    }

    @Test
    fun testPartyMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("party", "dancing queen", "abba"))
        assertTrue(CategoryFilterMatchers.matchesCategory("party", "stayin' alive", "bee gees"))
        assertTrue(CategoryFilterMatchers.matchesCategory("party", "uptown funk", "bruno mars"))
        assertTrue(CategoryFilterMatchers.matchesCategory("dance", "awitin mo at isasayaw ko", "vst & company"))
        assertFalse(CategoryFilterMatchers.matchesCategory("party", "my heart will go on", "celine dion"))
    }

    @Test
    fun testBiritMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("birit", "halik", "aegis"))
        assertTrue(CategoryFilterMatchers.matchesCategory("birit", "luha", "aegis"))
        assertTrue(CategoryFilterMatchers.matchesCategory("birit", "dadalhin", "regine velasquez"))
        assertTrue(CategoryFilterMatchers.matchesCategory("birit", "i will always love you", "whitney houston"))
        assertTrue(CategoryFilterMatchers.matchesCategory("aegis", "basang basa sa ulan", "aegis"))
        assertFalse(CategoryFilterMatchers.matchesCategory("birit", "macarena", "los del rio"))
    }

    @Test
    fun testDuetMatching() {
        assertTrue(CategoryFilterMatchers.matchesCategory("duet", "beauty and the beast", "peabo bryson & celine dion"))
        assertTrue(CategoryFilterMatchers.matchesCategory("duet", "islands in the stream", "kenny rogers & dolly parton"))
        assertTrue(CategoryFilterMatchers.matchesCategory("duet", "a whole new world feat. lea salonga", "peabo bryson"))
        assertTrue(CategoryFilterMatchers.matchesCategory("duets", "endless love", "lionel richie & diana ross"))
        assertFalse(CategoryFilterMatchers.matchesCategory("duet", "solo song", "elvis presley"))
    }

    @Test
    fun testEdgeCases() {
        assertFalse(CategoryFilterMatchers.matchesCategory("", "title", "artist"))
        assertFalse(CategoryFilterMatchers.matchesCategory("unknown_category", "title", "artist"))
        assertTrue(CategoryFilterMatchers.matchesCategory("OPM", "TITLE", "ERASERHEADS"))
    }

    @Test
    fun testResolveCategoryKey() {
        org.junit.Assert.assertEquals("birit", CategoryFilterMatchers.resolveCategoryKey("birit"))
        org.junit.Assert.assertEquals("birit", CategoryFilterMatchers.resolveCategoryKey("aegis"))
        org.junit.Assert.assertEquals("opm", CategoryFilterMatchers.resolveCategoryKey("opm hits"))
        org.junit.Assert.assertEquals("rock90s", CategoryFilterMatchers.resolveCategoryKey("90s rock"))
        org.junit.Assert.assertEquals("hugot", CategoryFilterMatchers.resolveCategoryKey("love songs"))
        org.junit.Assert.assertEquals("party", CategoryFilterMatchers.resolveCategoryKey("dance"))
        org.junit.Assert.assertEquals("duet", CategoryFilterMatchers.resolveCategoryKey("duets"))
        org.junit.Assert.assertNull(CategoryFilterMatchers.resolveCategoryKey("hotel california"))
    }

    @Test
    fun testIsCategorySelfQuery() {
        assertTrue(CategoryFilterMatchers.isCategorySelfQuery("birit", "birit"))
        assertTrue(CategoryFilterMatchers.isCategorySelfQuery("birit", "aegis"))
        assertTrue(CategoryFilterMatchers.isCategorySelfQuery("birit", ""))
        assertTrue(CategoryFilterMatchers.isCategorySelfQuery("opm", "opm hits"))
        assertTrue(CategoryFilterMatchers.isCategorySelfQuery("rock90s", "rock"))
        assertFalse(CategoryFilterMatchers.isCategorySelfQuery("birit", "halik"))
        assertFalse(CategoryFilterMatchers.isCategorySelfQuery("opm", "eraserheads"))
    }
}
