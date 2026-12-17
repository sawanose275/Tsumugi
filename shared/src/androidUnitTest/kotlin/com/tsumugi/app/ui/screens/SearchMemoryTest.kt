package com.tsumugi.app.ui.screens
import com.tsumugi.app.data.model.*
import org.junit.Assert.*
import org.junit.Test

class SearchMemoryTest {
    private fun anime(id:String,title:String,mal:String?,year:String="2013") =
        Hit(id.substringBefore("-"),"test",CatalogItem(id,MediaType.VIDEO,VideoSubtype.ANIME,"test",title,malId=mal,year=year))

    @Test fun mergesMatchedIdsAndKeepsSeasonsSeparate() {
        val hits=listOf(anime("al-1","Attack on Titan","1"),anime("mal-1","Shingeki no Kyojin","1"),
            anime("al-2","Attack on Titan Season 2","2","2017"),anime("al-3","Attack on Titan OVA","3"))
        assertEquals(listOf(2,1,1),groupHits(hits).map { it.size })
    }
    @Test fun handlesAliasesAndTypos() {
        assertEquals("Attack on Titan",expandTitle("AOT",emptyList()))
        assertEquals("Jujutsu Kaisen",expandTitle("jujtsu kaisen",emptyList()))
        assertEquals("Frieren",expandTitle("Friren",listOf("Frieren")))
    }
    @Test fun remakesAreSeparate() {
        assertEquals(2,groupHits(listOf(anime("a-1","Title",null),anime("b-1","Title",null,"2020"))).size)
    }
}