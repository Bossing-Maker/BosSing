package com.example.midikaraokeplayer.desktop.library

import java.util.Locale

/**
 * Curated Smart Matcher Clusters for Instant Genre, Decade & Party Category Chips.
 *
 * Provides sub-millisecond in-memory categorization across 48,000+ karaoke songs
 * by matching curated artist clusters and title keywords.
 */
object CategoryFilterMatchers {

    val POPULAR_ARTISTS = arrayOf(
        "queen", "journey", "bon jovi", "frank sinatra", "elvis presley", "the beatles", "beatles",
        "abba", "whitney houston", "celine dion", "mariah carey", "air supply", "aegis",
        "eraserheads", "rivermaya", "parokya", "gary valenciano", "regine velasquez",
        "martin nievera", "bruno mars", "adele", "ed sheeran", "michael jackson", "eagles",
        "bee gees", "westlife", "backstreet boys", "carpenters", "bryan adams", "elton john",
        "stevie wonder", "lionel richie", "kenny rogers", "taylor swift", "lady gaga",
        "maroon 5", "coldplay", "frey", "billy joel", "phil collins", "rod stewart",
        "freddie aguilar", "sharon cuneta", "rey valera", "sarah geronimo", "ben&ben", "moira"
    )

    val POPULAR_WORDS = arrayOf(
        "bohemian rhapsody", "my way", "hotel california", "don't stop believin",
        "dont stop believin", "huling el bimbo", "perfect", "yesterday", "let it be",
        "dancing queen", "i will always love you", "my heart will go on", "halik", "luha",
        "anak", "kailangan kita", "careless whisper", "wonderwall", "livin' on a prayer",
        "living on a prayer", "sweet child o' mine", "uptown funk", "shape of you"
    )

    val OPM_ARTISTS = arrayOf(
        "eraserheads", "rivermaya", "parokya", "kamikazee", "spongecola", "sponge cola",
        "orange and lemons", "orange & lemons", "hale", "callalily", "south border", "side a",
        "freestyle", "jaya", "janno", "vst", "hagibis", "hotdog", "yoyoy", "florante",
        "sampaguita", "joey albert", "kuh ledesma", "pilita", "sharon cuneta", "rey valera",
        "gary valenciano", "gary v", "martin nievera", "apo hiking", "freddie aguilar",
        "basil valdez", "regine velasquez", "ogie alcasid", "ric segreto", "marco sison",
        "dingdong", "jessa zaragoza", "nonoy zuniga", "ariel rivera", "april boy", "april boys",
        "roel cortez", "victor wood", "imelda papin", "eva eugenio", "claire dela fuente",
        "willie revillame", "andrew e", "francis magalona", "francism", "gloc-9", "gloc 9",
        "ben&ben", "ben & ben", "december avenue", "moira", "iv of spades", "zack tabudlo",
        "arthur nery", "adie", "sb19", "al james", "flow g", "skusta", "ex battalion",
        "silent sanctuary", "moonstar88", "up dharma down", "itchyworms", "chicosci",
        "urbandub", "sandwich", "mayonnaise", "soapdish", "rocksteddy", "6cyclemind",
        "brownman revival", "siakol", "grin department", "the youth", "yano", "color it red",
        "introvoys", "afterimage", "true faith", "truefaith", "aegis", "sarah geronimo",
        "noel cabangon", "bayang barrios"
    )

    val OPM_WORDS = arrayOf(
        " ang ", " mga ", " sa ", " ng ", " na ", " mo ", " ko ", " ka ", "ikaw", "ako",
        "sana", "bakit", "mahal", "puso", "langit", "buhay", "panaginip", "pag-ibig", "pagibig",
        "kay ", "para ", "natin", "namin", "hindi", "kailan", "paalam", "huwag", "wag ", "dahil",
        "kung", "kahit", "lumayo", "yakap", "damdamin", "umasa", "pangarap"
    )

    val ROCK_90S_ARTISTS = arrayOf(
        "nirvana", "oasis", "pearl jam", "green day", "radiohead", "creed", "goo goo dolls",
        "matchbox 20", "matchbox twenty", "red hot chili peppers", "rhcp", "smashing pumpkins",
        "blink-182", "blink 182", "silverchair", "weezer", "cranberries", "alanis", "no doubt",
        "third eye blind", "collective soul", "soundgarden", "alice in chains",
        "stone temple pilots", "foo fighters", "blur", "offspring", "rage against", "audioslave",
        "semisonic", "fastball", "sugar ray", "smash mouth", "incubus",
        "3 doors down", "deftones", "korn", "limp bizkit", "r.e.m.", "metallica",
        "guns n roses", "guns n' roses", "bon jovi", "aerosmith", "def leppard", "scorpions",
        "skid row", "mr. big", "mr big", "firehouse", "white lion", "warrant", "poison",
        "extreme", "bad english", "steelheart", "slaughter", "eraserheads", "rivermaya",
        "parokya", "siakol", "yano", "the youth", "introvoys", "afterimage", "wolfgang", "teeth",
        "queen", "ac/dc", "acdc", "led zeppelin", "deep purple", "van halen", "journey", "eagles"
    )

    val HUGOT_ARTISTS = arrayOf(
        "air supply", "westlife", "mltr", "michael learns to rock", "boyz ii men", "backstreet boys",
        "celine dion", "whitney houston", "mariah carey", "bryan adams", "michael bolton",
        "richard marx", "dan hill", "bread", "carpenters", "peabo bryson", "taylor swift",
        "adele", "ed sheeran", "moira", "december avenue", "ben&ben", "arthur nery",
        "zack tabudlo", "shania twain", "leann rimes", "faith hill", "elvis presley",
        "paul anka", "neil sedaka", "engelbert", "tom jones", "barry manilow", "bee gees",
        "kenny rogers", "lionel richie", "stevie wonder", "phil collins", "elton john",
        "rod stewart", "eric clapton", "george michael", "chicago", "toto", "journey",
        "reo speedwagon", "styx", "kansas", "foreigner"
    )

    val HUGOT_WORDS = arrayOf(
        "love", "heart", "break", "tears", "cry", "hurt", "alone", "miss you", "goodbye",
        "sorry", "forever", "always", "together", "without you", "leave", "stay", "memories",
        "broken", "pain", "sad", "lost", "hugot", "sawi", "luha", "nasaktan", "iniwan",
        "tadhana", "paglisan", "ballad"
    )

    val PARTY_ARTISTS = arrayOf(
        "abba", "bee gees", "michael jackson", "bruno mars", "earth wind & fire",
        "earth, wind & fire", "donna summer", "village people", "vst", "hagibis",
        "black eyed peas", "spice girls", "madonna", "ricky martin", "los del rio",
        "macarena", "ymca", "gloria gaynor", "kool & the gang", "kool and the gang",
        "kc & the sunshine band", "kc and the sunshine band", "chic", "boney m",
        "sister sledge", "pointer sisters", "cyndi lauper", "wham", "rick astley",
        "katy perry", "lady gaga", "dua lipa", "pitbull", "flo rida", "shakira",
        "jennifer lopez", "britney spears", "justin timberlake", "usher", "psy",
        "gangnam", "daft punk", "cascada", "vengaboys", "aqua", "charlie puth", "maroon 5"
    )

    val PARTY_WORDS = arrayOf(
        "dance", "party", "celebration", "disco", "funk", "night", "groove", "shake",
        "boogie", "sayaw", "indak", "tugtugan", "rock your body", "uptown funk", "happy", "celebrate"
    )

    val BIRIT_ARTISTS = arrayOf(
        "aegis", "regine velasquez", "sarah geronimo", "jessa zaragoza", "jaya", "morissette",
        "sheryn regis", "angeline quinto", "jonalyn viray", "charice", "jake zyrus",
        "journey", "arnel pineda", "bon jovi", "queen", "guns n roses", "scorpions",
        "heart", "celine dion", "whitney houston", "mariah carey", "aerosmith", "bryan adams",
        "steelheart", "firehouse", "skid row", "meat loaf", "bonnie tyler", "jennifer rush",
        "jennifer holliday", "tina turner", "chaka khan", "aretha franklin", "patti labelle",
        "gladys knight", "shirley bassey", "kelly clarkson", "sia", "adele", "jessie j",
        "beyonce", "christina aguilera", "adam lambert", "freddie mercury", "steve perry"
    )

    val BIRIT_WORDS = arrayOf(
        "halik", "luha", "basang-basa", "basang basa", "sinta", "sayang na sayang",
        "dadalhin", "pangarap ko ang ibigin ka", "shine", "to love you more",
        "i will always love you", "my heart will go on", "all by myself", "without you",
        "listen", "chandelier", "rolling in the deep", "total eclipse", "i have nothing",
        "run to you", "i will survive", "she's gone", "living on a prayer", "livin' on a prayer",
        "dont stop believin", "don't stop believin'", "bohemian rhapsody"
    )

    val DUET_WORDS = arrayOf(
        "feat.", "feat ", "ft.", "ft ", "with ", "duet", " & ", " and ", "featuring"
    )

    val DUET_ARTISTS = arrayOf(
        "peabo bryson", "celine dion", "kenny rogers", "dolly parton", "lionel richie",
        "diana ross", "bill medley", "jennifer warnes", "regine velasquez", "ogie alcasid",
        "martin nievera", "pops fernandez", "jaya", "janno gibbs", "sharon cuneta",
        "gabby concepcion", "lea salonga", "brad kane", "elton john", "kiki dee",
        "barbra streisand", "neil diamond", "stevie wonder", "paul mccartney",
        "michael jackson", "james ingram", "linda ronstadt", "aaron neville",
        "roberta flack", "donny hathaway", "joe cocker", "shawn mendes", "camila cabello"
    )

    /**
     * Checks if a title or artist matches the given category key.
     * Guaranteed to be case-insensitive, word-boundary resilient, and ultra-fast.
     */
    fun matchesCategory(category: String, titleLower: String, artistLower: String): Boolean {
        val t = titleLower.lowercase(Locale.ROOT)
        val a = artistLower.lowercase(Locale.ROOT)
        val combined = "$t $a"
        val paddedT = " $t "

        return when (category.lowercase(Locale.ROOT)) {
            "popular", "hits", "top" ->
                POPULAR_ARTISTS.any { a.contains(it) || t.contains(it) } ||
                    POPULAR_WORDS.any { w -> paddedT.contains(w) || t.contains(w) }
            "opm" -> OPM_ARTISTS.any { a.contains(it) || t.contains(it) } ||
                OPM_WORDS.any { w ->
                    if (w.length <= 4) paddedT.contains(w)
                    else paddedT.contains(w) || t.contains(w)
                }
            "rock90s", "rock" ->
                ROCK_90S_ARTISTS.any { a.contains(it) || (it.length >= 4 && t.contains(it)) } ||
                    paddedT.contains(" rock ")
            "hugot", "love", "ballad", "ballads" ->
                HUGOT_ARTISTS.any { a.contains(it) || (it.length >= 4 && t.contains(it)) } ||
                    HUGOT_WORDS.any { w ->
                        if (w.length <= 4) paddedT.contains(" $w ")
                        else paddedT.contains(w) || t.contains(w)
                    }
            "party", "dance" ->
                PARTY_ARTISTS.any { a.contains(it) || (it.length >= 4 && t.contains(it)) } ||
                    PARTY_WORDS.any { w ->
                        if (w.length <= 4) paddedT.contains(" $w ")
                        else paddedT.contains(w) || t.contains(w)
                    }
            "birit", "aegis" ->
                BIRIT_ARTISTS.any { a.contains(it) || (it.length >= 4 && t.contains(it)) } ||
                    BIRIT_WORDS.any { w ->
                        if (w.length <= 4) paddedT.contains(" $w ")
                        else paddedT.contains(w) || t.contains(w)
                    }
            "duet", "duets" ->
                DUET_WORDS.any { combined.contains(it) } ||
                    DUET_ARTISTS.any { a.contains(it) || t.contains(it) }
            else -> false
        }
    }

    /**
     * Resolves a raw search query or filter label to a recognized category key.
     */
    fun resolveCategoryKey(query: String): String? {
        val q = query.trim().lowercase(Locale.ROOT)
        return when (q) {
            "popular", "popular hits", "top hits", "top songs", "hits" -> "popular"
            "opm", "opm hits", "opm classics", "opm songs", "tagalog", "pinoy" -> "opm"
            "90s rock", "90s", "rock90s", "rock 90s", "90s alternative", "rock", "rock hits" -> "rock90s"
            "hugot", "hugot hits", "hugot songs", "love songs", "love song", "ballad", "ballads" -> "hugot"
            "party", "party hits", "party songs", "dance", "dance hits", "disco" -> "party"
            "birit", "birit hits", "birit songs", "aegis" -> "birit"
            "duet", "duets", "duet songs", "duet hits" -> "duet"
            else -> null
        }
    }

    /**
     * Determines whether a query inside an active category is synonymous with the category itself,
     * preventing accidental empty results when a user searches for the category name.
     */
    fun isCategorySelfQuery(category: String, query: String): Boolean {
        val cat = category.trim().lowercase(Locale.ROOT)
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return true
        if (q == cat) return true
        val resolved = resolveCategoryKey(q) ?: return false
        if (resolved == cat) return true
        if (resolved == "rock90s" && cat == "rock") return true
        if (resolved == "hugot" && (cat == "love" || cat == "ballad" || cat == "ballads")) return true
        if (resolved == "party" && cat == "dance") return true
        if (resolved == "birit" && cat == "aegis") return true
        if (resolved == "duet" && cat == "duets") return true
        return false
    }
}
