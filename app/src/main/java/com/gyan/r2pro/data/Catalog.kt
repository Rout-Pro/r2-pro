package com.gyan.r2pro.data

/**
 * R2 PRO catalog model.
 *
 * All titles in the bundled catalog are ORIGINAL fictional works created for
 * R2 PRO. No real movie/anime titles and no copyrighted artwork are used.
 * In Stage 4 (TMDB) metadata will come from the TMDB API; in Stage 5 the
 * [VideoSource] of each title will point at licensed HLS/DASH streams.
 */

enum class ContentType(val label: String) {
    MOVIE("Movie"),
    ANIME("Anime"),
    SERIES("Series")
}

data class Episode(
    val number: Int,
    val title: String,
    val durationMin: Int,
    val audioLanguages: List<String>,
    val subtitles: List<String>,
    val season: Int = 1,
    /** Skip-intro timing metadata (seconds). Null = unknown, button hidden. */
    val introStartSec: Int? = null,
    val introEndSec: Int? = null
)

/**
 * Honest playback availability for a title (Stage 4/5).
 * Metadata existing never implies streaming rights.
 */
enum class Availability(val label: String) {
    METADATA_ONLY("Metadata Only"),
    LICENSED_AVAILABLE("Licensed Available"),
    COMING_SOON("Coming Soon"),
    UNAVAILABLE("Unavailable"),
    /** Bundled original titles playable via the clearly labelled sample stream. */
    SAMPLE_PREVIEW("Sample Preview")
}

data class TitleItem(
    val id: String,
    val type: ContentType,
    val title: String,
    val description: String,
    val year: Int,
    val genres: List<String>,
    val rating: Double,
    val runtimeMin: Int?,                 // movies
    val seasons: Int,                     // series / anime (0 for movies)
    val episodes: List<Episode>,          // series / anime (empty for movies)
    val language: String,
    val ageRating: String,
    val cast: List<String>,
    val popularity: Int,                  // 0..100
    val addedDaysAgo: Int,
    val dubbed: Boolean = false,
    val subbed: Boolean = false,
    val availability: Availability = Availability.SAMPLE_PREVIEW,
    /** Licensed asset reference/URL (Stage 5/6). Never an unauthorized source. */
    val videoAssetUrl: String? = null,
    val published: Boolean = true,
    val featured: Boolean = false,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    /** Metadata provenance: "R2 PRO Original", "TMDB", "AniList", ... */
    val metadataSource: String = "R2 PRO Original",
    val externalId: String? = null,
    /** Deterministic seed that drives the procedural poster artwork. */
    val artSeed: Int,
    /** Stage 15 licensing territories: ISO country codes, or GLOBAL. */
    val regions: List<String> = listOf("GLOBAL"),
    /** Licensed trailer asset URL. Null = no trailer connected (never faked). */
    val trailerUrl: String? = null
) {
    /**
     * Numeric age floor parsed from "7+"/"13+"/"16+"/"18+".
     * A blank/unknown rating is treated as 18+ (fail closed for child
     * profiles) unless it explicitly says all-ages; previously "" parsed
     * to 0 and an unrated title was visible to every child profile.
     */
    val ageValue: Int
        get() {
            val digits = ageRating.filter { it.isDigit() }
            if (digits.isNotEmpty()) return digits.toIntOrNull()?.coerceIn(0, 99) ?: 18
            return if (ageRating.trim().lowercase() in
                setOf("all", "all ages", "everyone", "g", "u", "tv-y", "0+")
            ) 0 else 18
        }

    fun availableInRegion(region: String): Boolean =
        regions.any { it.equals("GLOBAL", ignoreCase = true) || it.equals(region, ignoreCase = true) }
    val isEpisodic: Boolean get() = type != ContentType.MOVIE

    /** Play is enabled only with a licensed asset or the labelled sample. */
    val playable: Boolean
        get() = availability == Availability.SAMPLE_PREVIEW ||
            (availability == Availability.LICENSED_AVAILABLE &&
                videoAssetUrl?.startsWith("https://") == true)

    val playBlockedReason: String?
        get() = when {
            playable -> null
            availability == Availability.COMING_SOON -> "Coming Soon"
            availability == Availability.UNAVAILABLE -> "Unavailable"
            availability == Availability.LICENSED_AVAILABLE &&
                !videoAssetUrl.isNullOrBlank() -> "Licensed asset URL must be https://"
            availability == Availability.LICENSED_AVAILABLE -> "Licensed asset not connected"
            else -> "Metadata only — no licensed video"
        }
    val runtimeLabel: String
        get() = if (runtimeMin != null) {
            val h = runtimeMin / 60
            val m = runtimeMin % 60
            if (h > 0) "${h}h ${m}m" else "${m}m"
        } else {
            "$seasons Season${if (seasons == 1) "" else "s"}"
        }
}

/** Where a title's video comes from. Licensed streams plug in here (Stage 5). */
data class VideoSource(
    val url: String,
    val isSample: Boolean,
    val label: String
)

object StreamingConfig {
    /**
     * SAMPLE preview stream only: a public Blender open movie (Big Buck Bunny,
     * CC-BY). This exists so the player is fully testable before licensed
     * content is connected. It is clearly labelled in the player UI.
     * NEVER point this at unauthorized or scraped movie sources.
     */
    val sampleSource = VideoSource(
        url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        isSample = true,
        label = "Sample preview stream — licensed content connects in the streaming stage"
    )

}

/**
 * Backend configuration placeholders.
 * NOT CONFIGURED — Stage 3 (Supabase) and Stage 4 (TMDB) fill these in.
 * Never hardcode real keys in source; inject them via build config / CI secrets.
 */
object BackendConfig {
    const val SUPABASE_URL = ""        // NOT CONFIGURED — Stage 3
    const val SUPABASE_ANON_KEY = ""   // NOT CONFIGURED — Stage 3
    const val TMDB_API_KEY = ""        // NOT CONFIGURED — Stage 4

    /** AniList GraphQL needs no key for public metadata reads. */
    const val ANILIST_ENDPOINT = "https://graphql.anilist.co"
    /** Supabase Edge Function that mints signed playback URLs (Stage 5). */
    const val SIGNED_URL_FUNCTION = "signed-playback-url"

    val supabaseConfigured: Boolean get() = SUPABASE_URL.isNotBlank() && SUPABASE_ANON_KEY.isNotBlank()
    val tmdbConfigured: Boolean get() = TMDB_API_KEY.isNotBlank()
    val supabaseStatus: String get() = if (supabaseConfigured) "Configured" else "NOT CONFIGURED"
    val tmdbStatus: String get() = if (tmdbConfigured) "Configured" else "NOT CONFIGURED"
}

/** Pure catalog visibility rules shared by AppState and JVM unit tests. */
object CatalogVisibility {
    fun visible(titles: List<TitleItem>, maxAge: Int, region: String): List<TitleItem> =
        titles.filter {
            it.published && it.ageValue <= maxAge && it.availableInRegion(region)
        }

    fun ageBlocked(item: TitleItem, maxAge: Int): Boolean = item.ageValue > maxAge
}

/** Repository boundary: local implementation now, Supabase/TMDB later. */
interface CatalogRepository {
    fun all(): List<TitleItem>
    fun byId(id: String): TitleItem?
}

class LocalCatalogRepository : CatalogRepository {
    override fun all(): List<TitleItem> = Catalog.titles
    override fun byId(id: String): TitleItem? = Catalog.titles.firstOrNull { it.id == id }
}

private fun eps(count: Int, baseMin: Int, names: List<String>, audio: List<String>, subs: List<String>): List<Episode> =
    (1..count).map { n ->
        Episode(
            number = n,
            title = names.getOrElse(n - 1) { "Chapter $n" },
            durationMin = baseMin + (n % 5),
            audioLanguages = audio,
            subtitles = subs,
            season = 1,
            // Sample timing metadata so Skip Intro is metadata-driven.
            introStartSec = 5,
            introEndSec = 85
        )
    }

object Catalog {
    val genres = listOf(
        "Action", "Adventure", "Comedy", "Horror", "Thriller",
        "Romance", "Sci-Fi", "Animation", "Drama", "Fantasy"
    )
    val languages = listOf("Hindi", "English", "Japanese", "Korean")

    val titles: List<TitleItem> = listOf(
        TitleItem(
            id = "neon-ronin", type = ContentType.ANIME, title = "Neon Ronin",
            description = "A masterless swordsman drifts through a rain-soaked neon capital, hired to protect the one witness who can burn the city's ruling syndicate to the ground.",
            year = 2025, genres = listOf("Action", "Animation", "Drama"), rating = 9.1,
            runtimeMin = null, seasons = 2,
            episodes = eps(12, 23, listOf("Rain Over Sector Nine", "The Last Contract", "Paper Lanterns", "A Blade Named Mercy", "The Witness", "Glass District", "Old Debts", "Neon Funeral", "The Ronin's Oath", "Syndicate Rising", "Ashes of Honor", "Dawn Duel"), listOf("Japanese", "Hindi", "English"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "16+",
            cast = listOf("Kaito Mori", "Aya Fujiwara", "Ren Takahashi", "Sora Ishida"),
            popularity = 98, addedDaysAgo = 2, dubbed = true, subbed = true, artSeed = 11
        ),
        TitleItem(
            id = "moonfall-city", type = ContentType.MOVIE, title = "Moonfall City",
            description = "When the moon begins its slow fall toward Earth, a disgraced pilot and a young astronomer race across a drowning city to reach the last evacuation ark.",
            year = 2025, genres = listOf("Sci-Fi", "Thriller", "Drama"), rating = 8.7,
            runtimeMin = 128, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "13+",
            cast = listOf("Elena Voss", "Marcus Reid", "Priya Nair", "Tomás Herrera"),
            popularity = 95, addedDaysAgo = 1, artSeed = 23,
            regions = listOf("IN", "US", "GB", "AE")
        ),
        TitleItem(
            id = "the-silent-tide", type = ContentType.MOVIE, title = "The Silent Tide",
            description = "A lighthouse keeper on a vanishing island discovers the tide has started carrying memories instead of water — and one of them is his own forgotten past.",
            year = 2024, genres = listOf("Drama", "Romance", "Fantasy"), rating = 8.9,
            runtimeMin = 114, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "13+",
            cast = listOf("Jonah Beck", "Mara Lindqvist", "Felix Arnaud"),
            popularity = 88, addedDaysAgo = 9, artSeed = 37
        ),
        TitleItem(
            id = "starforge-academy", type = ContentType.ANIME, title = "Starforge Academy",
            description = "At an academy floating above the clouds, cadets forge weapons from fallen stars. One scholarship student with no star at all may be the strongest of them.",
            year = 2024, genres = listOf("Animation", "Adventure", "Fantasy"), rating = 8.8,
            runtimeMin = null, seasons = 3,
            episodes = eps(13, 24, listOf("The Starless Cadet", "First Forging", "Sky Trials", "Rival of Embers", "The Broken Constellation", "Midnight Forge", "Tournament of Sparks", "A Star Is Born", "The Hollow Sky", "Betrayal Above Clouds", "Forge of Dawn", "The Final Exam", "Graduation of Fire"), listOf("Japanese", "English"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "13+",
            cast = listOf("Hina Sato", "Daichi Mori", "Yuna Park", "Leo Fernandes"),
            popularity = 92, addedDaysAgo = 5, dubbed = true, subbed = true, artSeed = 41
        ),
        TitleItem(
            id = "midnight-harbor", type = ContentType.SERIES, title = "Midnight Harbor",
            description = "Every night at 12:00 the harbor fog rolls in and one ship arrives that isn't on any manifest. A detective and a smuggler form an uneasy alliance to learn why.",
            year = 2025, genres = listOf("Thriller", "Drama", "Horror"), rating = 9.0,
            runtimeMin = null, seasons = 2,
            episodes = eps(8, 52, listOf("The Unlisted Ship", "Fog Line", "Cargo of Secrets", "The Harbormaster", "Salt and Smoke", "What the Tide Returned", "The Longest Night", "Manifest Zero"), listOf("English", "Hindi"), listOf("English", "Hindi")),
            language = "English", ageRating = "16+",
            cast = listOf("Clara Donovan", "Idris Kane", "Noor Haddad", "Viktor Petrov"),
            popularity = 94, addedDaysAgo = 3, artSeed = 53
        ),
        TitleItem(
            id = "paper-kingdoms", type = ContentType.ANIME, title = "Paper Kingdoms",
            description = "In a world folded from paper, a young mapmaker discovers a kingdom that was erased from every chart — and the origami dragon guarding its border.",
            year = 2023, genres = listOf("Animation", "Fantasy", "Adventure"), rating = 8.6,
            runtimeMin = null, seasons = 1,
            episodes = eps(12, 22, listOf("The Erased Kingdom", "Fold by Fold", "The Origami Dragon", "Ink and Ash", "The Cartographer's Daughter", "A River of Paper", "The Torn Atlas", "Kingdom of Cranes", "The Burning Library", "Unfolding", "The Last Page", "A New Map"), listOf("Japanese"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "7+",
            cast = listOf("Mei Tanaka", "Haru Kimura", "Aiko Nakamura"),
            popularity = 81, addedDaysAgo = 21, dubbed = false, subbed = true, artSeed = 67
        ),
        TitleItem(
            id = "velvet-heist", type = ContentType.MOVIE, title = "The Velvet Heist",
            description = "Five retired thieves reunite for one impossible job: stealing a diamond necklace from a moving train during a masquerade ball — without anyone noticing.",
            year = 2024, genres = listOf("Comedy", "Thriller", "Action"), rating = 8.2,
            runtimeMin = 107, seasons = 0, episodes = emptyList(),
            language = "Hindi", ageRating = "13+",
            cast = listOf("Arjun Mehra", "Kavita Rao", "Dev Malhotra", "Sara Thomas"),
            popularity = 86, addedDaysAgo = 7, artSeed = 71
        ),
        TitleItem(
            id = "ashen-crown", type = ContentType.SERIES, title = "Ashen Crown",
            description = "After the dragon wars, three siblings inherit a burned kingdom and a crown that whispers. Only one of them can hear what it truly wants.",
            year = 2024, genres = listOf("Fantasy", "Drama", "Action"), rating = 9.3,
            runtimeMin = null, seasons = 3,
            episodes = eps(10, 58, listOf("The Burned Throne", "Whispers", "Three Heirs", "The Ashen Court", "A Crown of Cinders", "The Dragon's Debt", "Betrayal at Emberfall", "The Whispering War", "Fire and Inheritance", "The True King"), listOf("English", "Hindi"), listOf("English", "Hindi")),
            language = "English", ageRating = "18+",
            cast = listOf("Seraphina Vale", "Caspian Vale", "Rowan Vale", "Maester Orin"),
            popularity = 97, addedDaysAgo = 12, artSeed = 83
        ),
        TitleItem(
            id = "ghost-frequency", type = ContentType.MOVIE, title = "Ghost Frequency",
            description = "A late-night radio host takes a call from a listener who died forty years ago. Every night the calls get closer — and the studio lights dim a little more.",
            year = 2025, genres = listOf("Horror", "Thriller"), rating = 8.4,
            runtimeMin = 99, seasons = 0, episodes = emptyList(),
            language = "Hindi", ageRating = "16+",
            cast = listOf("Rohan Kapoor", "Ananya Iyer", "Vikram Sethi"),
            popularity = 89, addedDaysAgo = 4, artSeed = 89
        ),
        TitleItem(
            id = "mecha-heart", type = ContentType.ANIME, title = "Mecha Heart",
            description = "A retired war mech is rebuilt as a rescue robot by a teenage mechanic. Together they protect a coastal city that no longer trusts machines.",
            year = 2025, genres = listOf("Animation", "Sci-Fi", "Action"), rating = 8.5,
            runtimeMin = null, seasons = 1,
            episodes = eps(12, 24, listOf("Rust and Sparks", "First Rescue", "The City That Fears Machines", "Overdrive", "A Heart of Steel", "Storm Surge", "The Old Pilot", "Broken Wings", "Signal Lost", "The Reckoning", "Heart Sync", "Guardian of the Coast"), listOf("Japanese", "Hindi"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "13+",
            cast = listOf("Yui Hamada", "Kenta Mori", "Rin Aoyama"),
            popularity = 90, addedDaysAgo = 6, dubbed = true, subbed = true, artSeed = 97
        ),
        TitleItem(
            id = "monsoon-letters", type = ContentType.MOVIE, title = "Monsoon Letters",
            description = "Two strangers keep receiving each other's misdelivered letters every monsoon. After seven years of writing back, they finally agree to meet — in the rain.",
            year = 2023, genres = listOf("Romance", "Drama", "Comedy"), rating = 8.8,
            runtimeMin = 121, seasons = 0, episodes = emptyList(),
            language = "Hindi", ageRating = "13+",
            cast = listOf("Ishaan Verma", "Meera Joshi", "Kabir Anand"),
            popularity = 84, addedDaysAgo = 30, artSeed = 103
        ),
        TitleItem(
            id = "the-last-cartographer", type = ContentType.MOVIE, title = "The Last Cartographer",
            description = "The world's maps are dissolving. The last cartographer sails beyond the edge of the known world to redraw reality before it fades completely.",
            year = 2024, genres = listOf("Adventure", "Fantasy", "Drama"), rating = 8.9,
            runtimeMin = 136, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "13+",
            cast = listOf("Silas Crane", "Amara Diallo", "Finn O'Connell"),
            popularity = 87, addedDaysAgo = 15, artSeed = 109
        ),
        TitleItem(
            id = "crimson-dojo", type = ContentType.ANIME, title = "Crimson Dojo",
            description = "A disgraced martial artist opens a dojo in the city's worst district and takes in students nobody else will teach. Their first tournament changes everything.",
            year = 2024, genres = listOf("Animation", "Action", "Comedy"), rating = 8.3,
            runtimeMin = null, seasons = 2,
            episodes = eps(12, 23, listOf("The Worst District", "First Students", "Broom Kata", "Rival Dojo", "The Tournament Draw", "Broken Boards", "Sensei's Past", "Street Finals", "The Crimson Belt", "No Retreat", "One More Round", "Champions of Nothing"), listOf("Japanese", "English"), listOf("English")),
            language = "Japanese", ageRating = "13+",
            cast = listOf("Genji Sato", "Mika Chen", "Taro Suzuki"),
            popularity = 82, addedDaysAgo = 18, dubbed = true, subbed = true, artSeed = 113
        ),
        TitleItem(
            id = "orbit-nine", type = ContentType.SERIES, title = "Orbit Nine",
            description = "Nine crew members. One station. A signal from deep space that knows each of their names. Trust becomes the scarcest resource in orbit.",
            year = 2025, genres = listOf("Sci-Fi", "Thriller", "Drama"), rating = 8.9,
            runtimeMin = null, seasons = 1,
            episodes = eps(8, 49, listOf("The Signal", "Nine Names", "Airlock", "The Quiet Deck", "Solar Storm", "Mutiny of One", "What It Wants", "Re-entry"), listOf("English"), listOf("English", "Hindi")),
            language = "English", ageRating = "16+",
            cast = listOf("Commander Reyes", "Dr. Ines Halvorsen", "Jae Park", "Moses Adeyemi"),
            popularity = 91, addedDaysAgo = 8, artSeed = 127
        ),
        TitleItem(
            id = "the-glass-alchemist", type = ContentType.ANIME, title = "The Glass Alchemist",
            description = "She can transmute anything into glass — including memories. When the royal court demands she crystallize a forbidden memory, she must choose what to shatter.",
            year = 2025, genres = listOf("Animation", "Fantasy", "Drama"), rating = 9.2,
            runtimeMin = null, seasons = 1,
            episodes = eps(12, 24, listOf("A Memory in Glass", "The Royal Summons", "Shattered Vows", "The Alchemist's Price", "Crystal Court", "What the Glass Remembers", "The Forbidden Memory", "Fracture Lines", "The King's Secret", "Breaking Point", "Molten Truth", "Clear as Dawn"), listOf("Japanese", "Hindi", "English"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "13+",
            cast = listOf("Lina Moreau", "Theo Ashworth", "Princess Sable"),
            popularity = 96, addedDaysAgo = 1, dubbed = true, subbed = true, artSeed = 131
        ),
        TitleItem(
            id = "desert-runner", type = ContentType.MOVIE, title = "Desert Runner",
            description = "A courier who carries water across a dried-up continent takes one last job: a sealed canister every warlord in the wasteland is willing to kill for.",
            year = 2024, genres = listOf("Action", "Adventure", "Sci-Fi"), rating = 8.1,
            runtimeMin = 118, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "16+",
            cast = listOf("Dana Cross", "Yusuf Rahman", "Old Man Ferris"),
            popularity = 80, addedDaysAgo = 25, artSeed = 137
        ),
        TitleItem(
            id = "seoul-after-midnight", type = ContentType.SERIES, title = "Seoul After Midnight",
            description = "A night-shift taxi driver in Seoul picks up passengers whose stories intertwine in ways none of them could imagine. Every fare changes a life.",
            year = 2024, genres = listOf("Drama", "Romance", "Comedy"), rating = 8.7,
            runtimeMin = null, seasons = 2,
            episodes = eps(10, 54, listOf("The First Fare", "Rainy Night in Hongdae", "The Singer", "Two Brothers", "The Wedding Dress", "Last Train Home", "The Old Couple", "A Stranger's Confession", "The Long Way Home", "Dawn Over Seoul"), listOf("Korean", "Hindi"), listOf("English", "Hindi")),
            language = "Korean", ageRating = "13+",
            cast = listOf("Han Ji-woo", "Seo Yeon-ah", "Park Dong-hyun"),
            popularity = 88, addedDaysAgo = 14, artSeed = 139
        ),
        TitleItem(
            id = "haunted-reel", type = ContentType.MOVIE, title = "The Haunted Reel",
            description = "A film restorer finds a lost 1920s horror reel that shows a different ending every time it plays — and the audience in the footage is getting smaller.",
            year = 2023, genres = listOf("Horror", "Thriller", "Drama"), rating = 8.0,
            runtimeMin = 104, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "18+",
            cast = listOf("Edith Marlowe", "Hugo Brandt", "Clara Vane"),
            popularity = 76, addedDaysAgo = 40, artSeed = 149
        ),
        TitleItem(
            id = "sky-pirates-junior", type = ContentType.ANIME, title = "Sky Pirates Junior",
            description = "Four kids, one stolen airship, and a treasure map tattooed on a very grumpy cat. The sky's youngest pirate crew sets sail for the floating isles.",
            year = 2024, genres = listOf("Animation", "Adventure", "Comedy"), rating = 8.4,
            runtimeMin = null, seasons = 2,
            episodes = eps(13, 22, listOf("The Stolen Airship", "Captain Whiskers", "The Floating Isles", "Storm Pirates", "Treasure of the Clouds", "The Sky Market", "Mutiny of the Junior Crew", "The Cloud Whale", "Pirate Exams", "The Sunken Skyport", "A Map in Fur", "The Golden Gale", "Home Is the Sky"), listOf("Japanese", "Hindi"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "7+",
            cast = listOf("Pip Alvarez", "Nami Sato", "Bruno Klein", "Zuri Okafor"),
            popularity = 85, addedDaysAgo = 11, dubbed = true, subbed = true, artSeed = 151
        ),
        TitleItem(
            id = "iron-and-ivy", type = ContentType.MOVIE, title = "Iron and Ivy",
            description = "A blacksmith and a botanist in a walled city forge a secret garden — and a rebellion — one seed and one sword at a time.",
            year = 2025, genres = listOf("Romance", "Fantasy", "Drama"), rating = 8.6,
            runtimeMin = 112, seasons = 0, episodes = emptyList(),
            language = "English", ageRating = "13+",
            cast = listOf("Rowan Ash", "Ivy Chen", "Governor Hale"),
            popularity = 83, addedDaysAgo = 6, artSeed = 157
        ),
        TitleItem(
            id = "the-ninth-precinct", type = ContentType.SERIES, title = "The Ninth Precinct",
            description = "In a city where memories can be legally traded, a detective who refuses to sell his own investigates crimes nobody remembers committing.",
            year = 2025, genres = listOf("Thriller", "Sci-Fi", "Drama"), rating = 9.0,
            runtimeMin = null, seasons = 1,
            episodes = eps(8, 51, listOf("Memory Market", "The Forgotten Crime", "A Detective's Price", "The Witness Who Wasn't", "Traded Lives", "The Vault", "What He Sold", "Remember Everything"), listOf("English", "Hindi"), listOf("English", "Hindi")),
            language = "English", ageRating = "16+",
            cast = listOf("Detective Cole", "Mira Vance", "Silas Grey"),
            popularity = 93, addedDaysAgo = 2, artSeed = 163
        ),
        TitleItem(
            id = "laugh-track", type = ContentType.MOVIE, title = "Laugh Track",
            description = "A washed-up sitcom star discovers his life is being sweetened by a real laugh track only he can hear — and the audience is starting to heckle.",
            year = 2024, genres = listOf("Comedy", "Drama"), rating = 7.9,
            runtimeMin = 96, seasons = 0, episodes = emptyList(),
            language = "Hindi", ageRating = "13+",
            cast = listOf("Nikhil Sharma", "Tara Bhatt", "Old Producer D'Souza"),
            popularity = 74, addedDaysAgo = 33, artSeed = 167
        ),
        TitleItem(
            id = "spirit-line", type = ContentType.ANIME, title = "Spirit Line",
            description = "The last train of the night carries spirits to the other side. Its young conductor must decide which passengers truly belong on board.",
            year = 2023, genres = listOf("Animation", "Drama", "Fantasy"), rating = 9.4,
            runtimeMin = null, seasons = 1,
            episodes = eps(12, 23, listOf("The Last Train", "Ticket to the Other Side", "The Girl Who Stayed", "Station of Regrets", "A Spirit's Fare", "The Conductor's Rule", "Midnight Crossing", "The Passenger in White", "What the Living Owe", "The Final Stop", "Letting Go", "Dawn Platform"), listOf("Japanese"), listOf("English", "Hindi")),
            language = "Japanese", ageRating = "13+",
            cast = listOf("Renji Kato", "Hana Mori", "The Old Conductor"),
            popularity = 90, addedDaysAgo = 45, dubbed = false, subbed = true, artSeed = 173
        ),
        TitleItem(
            id = "crown-of-salt", type = ContentType.MOVIE, title = "Crown of Salt",
            description = "A pearl diver discovers a crown at the bottom of the sea that every coastal kingdom claims — and the sea itself seems determined to take back.",
            year = 2025, genres = listOf("Adventure", "Fantasy", "Action"), rating = 8.5,
            runtimeMin = 124, seasons = 0, episodes = emptyList(),
            language = "Hindi", ageRating = "13+",
            cast = listOf("Asha Rane", "Captain Deol", "Prince Varun"),
            popularity = 87, addedDaysAgo = 3, artSeed = 179
        )
    )

    val featured: TitleItem = titles.first { it.id == "neon-ronin" }

    fun similarTo(item: TitleItem, limit: Int = 8, pool: List<TitleItem> = titles): List<TitleItem> {
        if (limit <= 0) return emptyList()
        val itemGenres = item.genres.toSet()
        // Score once per title; sortedByDescending would re-run the selector
        // on every comparison.
        return pool.asSequence()
            .filter { it.id != item.id }
            .map { other ->
                other to (other.genres.count { it in itemGenres } * 10 +
                    (if (other.type == item.type) 5 else 0) + other.popularity / 10)
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
    }
}
