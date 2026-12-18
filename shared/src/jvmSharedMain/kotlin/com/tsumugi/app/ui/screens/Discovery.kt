package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.rememberRestorableLazyListState
import androidx.core.content.edit
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.text.style.TextOverflow
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.*
import com.tsumugi.app.data.model.*
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.components.*
import com.tsumugi.app.ui.theme.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import org.json.JSONArray

private fun readList(raw: String?): List<String> = runCatching {
    val a = JSONArray(raw ?: "[]")
    List(a.length()) { a.getString(it) }
}.getOrDefault(emptyList())

@Composable
internal fun Discovery(c: TsumugiContainer, raw: String, setQuery: (String)->Unit, tab: String, setTab: (String)->Unit,
                       targets: List<SearchTarget>, back: ()->Unit, open: (MediaType,String)->Unit) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    val prefs = LocalAppContext.current.getSharedPreferences("search_tools",0)
    val memory = c.searchMemory
    var filters by remember { mutableStateOf(memory.filters) }
    var history by remember { mutableStateOf(readList(prefs.getString("history", null))) }
    var bookmarks by remember { mutableStateOf(readList(prefs.getString("saved", null))) }
    var stars by remember { mutableStateOf(prefs.getStringSet("stars",emptySet()).orEmpty().toSet()) }
    var exclusions by remember { mutableStateOf(c.catalogRepo.hiddenGenres) }
    var dialog by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<List<Hit>>(emptyList()) }
    val libraryOrNull by c.libraryState.collectAsState()
    val library = libraryOrNull.orEmpty()
    fun saveHistory(next: List<String>) {
        history = next.take(20)
        prefs.edit { putString("history", JSONArray(history).toString()) }
    }
    fun saveBookmarks(next: List<String>) {
        bookmarks = next.distinct()
        prefs.edit { putString("saved", JSONArray(bookmarks).toString()) }
    }
    fun apply(next: Picks) { filters = next; memory.filters = next }
    val q = raw.trim()
    val local = filters["place"]?.toIntOrNull() ?: 0
    val downloads = if (local == 2) c.downloadsState.collectAsState().value else emptyList()
    val role = filters["mode"]?.toIntOrNull() ?: 0
    val cached = remember(library, local) { c.catalogRepo.suggestions() }
    val known = remember(cached, library, history) { (library.map { it.title } + cached.map { it.title } + history).distinct() }
    val term = remember(q, role, local) { if (role == 0 && local == 0) expandTitle(q, known.take(300)) else q }
    val suggestions by produceState<List<String>>(emptyList(),q,known) {
        value = withContext(Dispatchers.Default) {
        val key = folded(q)
        if (key.length < 2) emptyList() else known.filter {
            val name = folded(it)
            name != key && (key in name || nearTitle(key,name))
        }.take(5)
        }
    }
    LaunchedEffect(q) {
        if (q.length >= 2) { delay(1500); saveHistory(listOf(q) + (history - q)) }
    }
    var refresh by remember(q, tab, role, local) { mutableIntStateOf(0) }
    val hits = remember(q,tab,role,local) { mutableStateMapOf<String,List<Hit>>() }
    val waiting = remember(q,tab,role,local) { mutableStateMapOf<String,Boolean>() }
    val errors = remember(q,tab,role,local) { mutableStateMapOf<String,Boolean>() }
    val api = c.catalogRepo
    val remote = remember(targets,role,tab,stars) {
        if (role != 0) listOf(SearchTarget("crew-$role","AniList","",MediaType.VIDEO) { text, _ ->
            api.searchCredits(text,listOf("","Author","Studio","Director")[role])
        }) else buildList {
            addAll(targets)
            for (manga in listOf(true,false)) if (tab == "ALL" || tab == (if(manga) "MANGA" else "ANIME")) {
                add(SearchTarget("mal-$manga","MyAnimeList","",if(manga) MediaType.MANGA else MediaType.VIDEO) { text,_ ->
                    api.searchMal(text,manga)
                })
            }
        }.sortedWith(compareByDescending<SearchTarget> { it.id in stars }
            .thenBy { it.id.startsWith("ext") })
    }
    LaunchedEffect(q, term, remote, local, refresh) {
        if (local != 0 || q.length < 2) return@LaunchedEffect
        hits.keys.retainAll(remote.map { it.id }.toSet())
        waiting.clear(); errors.clear()
        if (refresh > 0) memory.failures.clear()
        val gate = Semaphore(6)
        val time = System.currentTimeMillis()
        remote.forEach { t ->
            val key = "${s.code}|${t.id}|$term|$q"
            val old = memory.results[key]
            fun publish(items: List<CatalogItem>) {
                hits[t.id] = items.distinctBy { it.id }.map { Hit(t.id,if(t.id.startsWith("anilist")) "AniList" else t.title,it) }
            }
            if (old != null) publish(old.second)
            if (refresh == 0 && old != null && time-old.first < 60000) return@forEach
            val failure = memory.failures[t.id]
            if (refresh == 0 && t.id.startsWith("ext") && failure != null && failure.first >= 3 && time-failure.second < 20000) {
                errors[t.id] = true
                return@forEach
            }
            waiting[t.id] = true
            launch {
                delay(350)
                gate.withPermit {
                    try {
                        val list = withTimeoutOrNull(if (t.id.startsWith("ext")) 45_000L else 20_000L) {
                            val partial = mutableListOf<CatalogItem>()
                            val emit: suspend (CatalogItem)->Unit = { item ->
                                withContext(Dispatchers.Main) { partial.add(item); publish(partial) }
                            }
                            val first = t.fetchProgressive(if (t.id.startsWith("cinemeta-")) q else term, emit)
                            if (first.isEmpty() && t.id.startsWith("ext")) {
                                if (waiting.keys.any { it.startsWith("anilist") }) delay(450)
                                val alias = (hits.values.flatten().map { it.item } + cached).firstOrNull { work ->
                                    work.type == t.mediaType && (work.alternateTitles + work.title).any { folded(it) == folded(term) }
                                }?.let { (it.alternateTitles + it.title).firstOrNull { name -> folded(name) != folded(term) } }
                                val fallback = q.takeIf { it != term } ?: alias
                                if (fallback != null) t.fetchProgressive(fallback,emit) else first
                            } else first
                        } ?: error("timeout")
                        ensureActive()
                        publish(list)
                        if (list.isNotEmpty() || !t.id.startsWith("ext")) {
                            memory.results[key] = System.currentTimeMillis() to list
                        }
                        memory.failures.remove(t.id)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Throwable) {
                        errors[t.id] = true
                        memory.failures[t.id] = ((memory.failures[t.id]?.first ?: 0)+1) to System.currentTimeMillis()
                    } finally { waiting.remove(t.id) }
                }
            }
        }
    }

    val localHits = remember(local,library,downloads,q,role) {
        val list = when(local) {
            1 -> library.map { api.getCachedItem(it.id) ?: CatalogItem(it.id,it.type,it.subtype,it.source,it.title,it.subtitle,coverUrl=it.coverUrl,year=it.year,rating=it.rating) }
            2 -> downloads.filter { it.status == DownloadStatus.COMPLETED }.distinctBy { it.mediaId }.map {
                val inferredSub = if (it.mediaType != MediaType.VIDEO) null else when {
                    it.mediaId.startsWith("al-anime-") || it.mediaId.startsWith("mal-anime-") ||
                        it.mediaId.startsWith("kitsu-anime-") || it.mediaId.startsWith("ext-anime|") ||
                        it.mediaId.startsWith("yz-anime|") -> VideoSubtype.ANIME
                    it.mediaId.startsWith("appletv-series-") || it.unitId.contains(':') -> VideoSubtype.SERIES
                    else -> VideoSubtype.MOVIE
                }
                api.getCachedItem(it.mediaId) ?: CatalogItem(it.mediaId, it.mediaType, subtype = inferredSub, source = it.sourceName, title = it.title, coverUrl = it.coverUrl)
            }
            else -> emptyList()
        }
        list.filter { item -> (if(role==0) listOf(item.title)+item.alternateTitles else item.credits).any {
            folded(q) in folded(it) || nearTitle(folded(q),folded(it))
        } }.map { Hit(it.source,it.source,it) }
    }
    val all = if (local == 0) hits.values.flatten() else localHits
    val groups by produceState<List<List<Hit>>>(emptyList(),all,filters,stars,exclusions,tab) {
        value = withContext(Dispatchers.Default) {
            val grouped = groupHits(all.filter { tab == "ALL" || it.item.subtype?.name == tab || it.item.type.name == tab }
                .sortedByDescending { it.source in stars })
            val kept = grouped.filter { group ->
                val items = group.map { it.item }
                val genres = items.flatMap { it.genres }
                genres.none { it.lowercase() in exclusions } &&
                    filters["genre"]?.let { g -> genres.any { it.contains(g,true) || s.translateGenre(it).contains(g,true) } } != false &&
                    filters["year"]?.let { year -> items.any { it.year == year } } != false &&
                    filters["score"]?.toDoubleOrNull()?.let { min -> items.any { (it.rating?.toDoubleOrNull() ?: -1.0) >= min } } != false &&
                    filters["lang"]?.let { lang -> items.any { it.language?.contains(lang,true)==true } } != false &&
                    filters["format"]?.let { f -> items.any { (it.format ?: it.subtype?.name.orEmpty()).contains(f,true) } } != false &&
                    filters["status"]?.let { st -> items.any { it.publication?.contains(st,true)==true } } != false
            }
            kept.sortedByDescending { group -> group.maxOf { h -> when(filters["sort"]) {
                "1" -> h.item.popularity?.toDouble() ?: 0.0
                "2" -> h.item.rating?.toDoubleOrNull() ?: 0.0
                "3" -> h.item.year?.toDoubleOrNull() ?: 0.0
                else -> (if(folded(h.item.title)==folded(q) || folded(h.item.title)==folded(term)) 100.0 else 0.0) + (if(h.source in stars) 10 else 0) + group.size
            } } }
        }
    }
    val pt = s.code=="pt"
    val places = listOf(s.catAll,s.navLibrary,s.downloadsTitle)
    val roles = listOf(s.titleLabel,s.authorLabel,if(pt)"Estúdio" else "Studio",if(pt)"Diretor" else "Director")
    val genres = remember(cached, all, exclusions) { (cached.flatMap { it.genres } + all.flatMap { it.item.genres } + exclusions).map { it.lowercase() }.distinct().sorted() }
    val fields = listOf(
        FilterField("place",s.search,FieldKind.SELECT,"0",places),
        FilterField("mode",s.filter,FieldKind.SELECT,"0",roles),
        FilterField("sort",s.sortOrder,FieldKind.SELECT,"0",listOf(s.sortDefault,s.sortPopular,s.sortScore,s.sortYear)),
        FilterField("genre",s.genre,FieldKind.TEXT), FilterField("year",s.sortYear,FieldKind.YEAR),
        FilterField("score","${s.sortScore} ≥ 0–10",FieldKind.TEXT),
        FilterField("lang","${s.languagesTitle} (pt, en…)",FieldKind.TEXT),
        FilterField("format","${s.mediaFormat} (TV, OVA, MOVIE…)",FieldKind.TEXT),
        FilterField("status","${s.statusLabel} (RELEASING, FINISHED…)",FieldKind.TEXT)
    )
    if(dialog=="filters") SourceFilterSheet(fields,filters,{ dialog="" },{
        it["score"] == null || it["score"]?.toDoubleOrNull()?.let { n -> n in 0.0..10.0 } == true
    }) { apply(it); dialog="" }
    if(dialog=="sources") SourceFilterSheet(targets.distinctBy { it.id }.map {
        FilterField(it.id,"★ ${it.title} · ${it.subtitle}",FieldKind.CHECK,"false")
    },stars.associateWith { "true" },{dialog=""},{true}) {
        stars=it.keys.toSet()
        prefs.edit { putStringSet("stars",stars) }
        dialog=""
    }
    if(dialog=="exclude") SourceFilterSheet(genres.map {
        FilterField(it,"✕ "+s.translateGenre(it.replaceFirstChar(Char::uppercase)),FieldKind.CHECK,"false")
    } + FilterField("_custom",s.genre,FieldKind.TEXT),exclusions.associateWith { "true" },{dialog=""},{true}) {
        exclusions=(it.keys-"_custom")+it["_custom"].orEmpty().split(',').map { g -> g.trim().lowercase() }.filter(String::isNotBlank)
        prefs.edit { putStringSet("excluded",exclusions) }
        api.hiddenGenres=exclusions
        api.clearShelfCache()
        dialog=""
    }
    fun visit(hit: Hit) {
        api.rememberItem(hit.item)
        if(q.isNotBlank()) saveHistory(listOf(q)+(history-q))
        selected=emptyList()
        open(hit.item.type,hit.item.id)
    }
    if(selected.isNotEmpty()) WorkDialog(c,selected,{selected=emptyList()},::visit)
    val listState = rememberRestorableLazyListState(c.searchSession.listAnchor)
    Column(Modifier.fillMaxSize().background(p.bg)) {
        TsumugiTopBar(s.search,onBack=back)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = ((maxWidth - 32.dp) / 120.dp).toInt().coerceIn(3, 6)
            val tileWidth = (maxWidth - 32.dp - 10.dp * (cols - 1)) / cols
        LazyColumn(state=listState,modifier=Modifier.fillMaxSize().navigationBarsPadding(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                SearchBarField(raw,setQuery,if(role==0) s.searchPlaceholder else roles[role])
                Spacer(Modifier.height(8.dp))
                SlidingSegmentedControl(options=listOf("ALL" to s.catAll,"MOVIE" to s.catMovies,"SERIES" to s.catSeries,"ANIME" to s.catAnime,"MANGA" to s.catManga),
                    selected=tab,onSelect=setTab,compact=true)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(filters.isNotEmpty(),{dialog="filters"},{Text(listOf(s.filter,places[local],roles[role]).joinToString(" · "))})
                    if(q.isNotBlank()) FilterChip(false,{
                        val saved=JSONObject().put("q",q).put("tab",tab).put("filters",JSONObject(filters)).toString()
                        saveBookmarks(listOf(saved)+bookmarks)
                    },{Text(s.saveAction)})
                    FilterChip(stars.isNotEmpty(),{dialog="sources"},{Text("★ "+s.sources)})
                    FilterChip(exclusions.isNotEmpty(),{dialog="exclude"},{Text("✕ "+s.genre)})
                }
                if(q.isNotBlank() && local==0 && (suggestions.isNotEmpty() || term!=q)) {
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        items((listOf(term)+suggestions).distinct().filter { it!=q }) { label ->
                            AssistChip({setQuery(label)},{Text(label)})
                        }
                    }
                }
            }
            if(q.isBlank()) {
                if(bookmarks.isNotEmpty()) item { Text(if(pt)"Buscas salvas" else "Saved searches",style=TsumugiType.headline,color=p.label) }
                items(bookmarks) { token ->
                    val data = remember(token) { runCatching { JSONObject(token) }.getOrNull() } ?: return@items
                    val choices = remember(data) { data.optJSONObject("filters") ?: JSONObject() }
                    val bq = data.optString("q")
                    val btab = data.optString("tab", "ALL")
                    Row {
                        Text(bq+" · "+(mapOf("ALL" to s.catAll,"ANIME" to s.catAnime,"MOVIE" to s.catMovies,"SERIES" to s.catSeries,"MANGA" to s.catManga)[btab] ?: s.catAll)+if(choices.length()>0) " · "+choices.length() else "",Modifier.weight(1f).clickable {
                            apply(choices.keys().asSequence().associateWith { choices.optString(it) })
                            setTab(btab);setQuery(bq)
                        }.padding(vertical=12.dp),color=p.label)
                        TextButton({saveBookmarks(bookmarks-token)}) { Text(s.remove) }
                    }
                }
                if(history.isNotEmpty()) {
                    item { Row { Text(s.history,Modifier.weight(1f),style=TsumugiType.headline,color=p.label);TextButton({saveHistory(emptyList())}) {Text(s.clear)} } }
                    items(history) { value ->
                        Row {
                            Text(value,Modifier.weight(1f).clickable {setQuery(value)}.padding(vertical=12.dp),color=p.label)
                            TextButton({saveHistory(history-value)}) {Text(s.remove)}
                        }
                    }
                }
            }
            if(q.length>=2 || local!=0) {
                item {
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Text("${s.search} · ${groups.size}",Modifier.weight(1f),color=p.labelSecondary)
                        if(waiting.isNotEmpty()) CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=p.accent)
                        if(local==0) TextButton({refresh++}) { Text(s.refresh) }
                    }
                    if(errors.isNotEmpty()) Text(s.loadError+" · "+remote.filter { errors.containsKey(it.id) }.map { it.title }.distinct().joinToString(),color=p.labelSecondary,style=TsumugiType.caption)
                    if(groups.isEmpty() && waiting.isEmpty() && errors.isEmpty()) Text(s.noResults,color=p.label)
                }
                items(groups.chunked(cols)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        row.forEach { entries ->
                            val main = entries.first().item
                            val catTag = main.format ?: main.subtitle ?: entries.first().label
                            Column(Modifier.width(tileWidth)) {
                                PosterTile(title=main.title,categoryTag=catTag,
                                    metaRight=main.year?.takeIf { it != catTag },coverUrl=CoverFiles.display(main.id,main.coverUrl),mediaType=main.type,width=tileWidth,
                                    onClick={ if(entries.size>1 || main.id.startsWith("al-")) selected=entries else visit(entries.first()) })
                                Text("${s.sources} · ${entries.distinctBy {it.source}.size}",Modifier.clickable {selected=entries}.padding(vertical=6.dp),color=p.accent,style=TsumugiType.caption)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkDialog(c:TsumugiContainer,entries:List<Hit>,close:()->Unit,visit:(Hit)->Unit) {
    val s=LocalTsumugiStrings.current
    val p=LocalTsumugiPalette.current
    val main=entries.firstOrNull {it.item.id.startsWith("al-")} ?: entries.first()
    val pt=s.code=="pt"
    var related by remember(main) { mutableStateOf<List<Pair<String,CatalogItem>>>(emptyList()) }
    var release by remember {mutableStateOf(true)}
    LaunchedEffect(main) { related=runCatching { c.catalogRepo.franchise(main.item) }.getOrDefault(emptyList()) }
    ModalBottomSheet(
        onDismissRequest=close,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=p.surface,
        contentColor=p.label
    ) {
        LazyColumn(
            modifier = Modifier.navigationBarsPadding(),
            contentPadding = PaddingValues(TsumugiSpacing.sheet),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(main.item.title,style=TsumugiType.headline)
                Text(listOfNotNull(main.item.year,main.item.format,main.item.rating,main.item.publication).joinToString(" · "))
                Text(main.item.genres.joinToString {s.translateGenre(it)},style=TsumugiType.caption)
            }
            items(entries) { h ->
                TextButton({ visit(h) }) { Text("${h.label} · ${h.item.title}") }
            }
            if(related.isNotEmpty()) {
                item {
                    Text(if(pt)"Franquia" else "Franchise",style=TsumugiType.headline)
                    Row {
                        FilterChip(release,{release=true},{Text(if(pt)"Lançamento" else "Release order")})
                        Spacer(Modifier.width(8.dp))
                        FilterChip(!release,{release=false},{Text(if(pt)"Sequência narrativa" else "Story sequence")})
                    }
                }
                val list=related.filter { c.catalogRepo.allowed(it.second) }+("CURRENT" to main.item)
                val labels=mapOf("PREQUEL" to "Anterior","SEQUEL" to "Continuação","CURRENT" to "Atual","SIDE_STORY" to "História paralela","ADAPTATION" to "Adaptação","SPIN_OFF" to "Derivado")
                val ordered=if(release) list.sortedBy {it.second.year ?: "9999"} else list.filter {it.first in listOf("PREQUEL","CURRENT","SEQUEL")}.sortedBy {listOf("PREQUEL","CURRENT","SEQUEL").indexOf(it.first)}
                items(ordered) { (relation,item) ->
                    TextButton({visit(Hit("al","AniList",item))}) {
                        Text(listOfNotNull(if(pt) labels[relation] ?: relation else relation,item.format,item.year,item.title).joinToString(" · "))
                    }
                }
            }
        }
    }
}
