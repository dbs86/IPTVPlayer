package com.david.iptvplayer.data

/** Marks a saved login as an M3U playlist rather than an Xtream account. */
const val M3U_USER = "__m3u__"

data class M3uPlaylist(
    val live: List<LiveChannel>,
    val liveCategories: List<Category>,
    val movies: List<Movie>,
    val movieCategories: List<Category>,
    val series: List<Series>,
    val seriesCategories: List<Category>,
    /** Series id -> episodes. */
    val episodes: Map<Int, List<Episode>>,
    /** Guide address from the playlist header (url-tvg), if any. */
    val epgUrl: String?,
)

private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
private val episodeRegex = Regex("""^(.*?)[\s._-]*[Ss](\d{1,2})[\s._-]*[Ee](\d{1,3})""")

private fun stableId(text: String): Int = text.hashCode() and 0x7fffffff

/** The text after the last comma that isn't inside quotes. */
private fun displayName(info: String): String {
    var inQuote = false
    var lastComma = -1
    for (i in info.indices) {
        val c = info[i]
        if (c == '"') inQuote = !inQuote
        else if (c == ',' && !inQuote) lastComma = i
    }
    return if (lastComma >= 0) info.substring(lastComma + 1).trim() else ""
}

private fun extensionOf(url: String): String =
    url.substringBefore('?').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 } ?: "mp4"

/**
 * Reads an M3U playlist. Entries with /movie/ in the address become movies, /series/ or names
 * like "Show S01E02" become shows with episodes, everything else is a live channel.
 */
fun parseM3u(lines: Sequence<String>): M3uPlaylist {
    val live = ArrayList<LiveChannel>()
    val movies = ArrayList<Movie>()
    val seriesMap = LinkedHashMap<String, Series>()
    val episodes = LinkedHashMap<Int, MutableList<Episode>>()
    val liveGroups = LinkedHashSet<String>()
    val movieGroups = LinkedHashSet<String>()
    val seriesGroups = LinkedHashSet<String>()
    var epgUrl: String? = null

    var info: String? = null
    for (raw in lines) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith("#EXTM3U")) {
            val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
            epgUrl = (attrs["url-tvg"] ?: attrs["x-tvg-url"])?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            continue
        }
        if (line.startsWith("#EXTINF")) {
            info = line
            continue
        }
        if (line.startsWith("#")) continue

        val extinf = info ?: continue
        info = null
        val url = line
        val attrs = attrRegex.findAll(extinf).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
        val name = displayName(extinf).ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Entry ${live.size + movies.size + 1}" }
        val group = attrs["group-title"]?.trim().takeUnless { it.isNullOrEmpty() } ?: "Other"
        val logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }

        val isSeriesUrl = url.contains("/series/")
        val isMovieUrl = url.contains("/movie/")
        val episodeMatch = if (isMovieUrl) null else episodeRegex.find(name)

        when {
            episodeMatch != null && (isSeriesUrl || !url.contains("/live/")) && episodeMatch.groupValues[1].isNotBlank() -> {
                val showName = episodeMatch.groupValues[1].trim()
                val season = episodeMatch.groupValues[2].toInt()
                val number = episodeMatch.groupValues[3].toInt()
                val key = showName.lowercase()
                val show = seriesMap.getOrPut(key) {
                    seriesGroups.add(group)
                    Series(id = stableId("series:$key"), name = showName, cover = logo, categoryId = group, rating = null)
                }
                episodes.getOrPut(show.id) { ArrayList() }.add(
                    Episode(
                        id = stableId(url).toString(),
                        season = season,
                        number = number,
                        title = name,
                        extension = extensionOf(url),
                        plot = null,
                        url = url,
                    ),
                )
            }

            isMovieUrl -> {
                movieGroups.add(group)
                movies.add(
                    Movie(
                        id = stableId(url),
                        name = name,
                        poster = logo,
                        categoryId = group,
                        rating = null,
                        extension = extensionOf(url),
                        url = url,
                    ),
                )
            }

            else -> {
                liveGroups.add(group)
                live.add(
                    LiveChannel(
                        id = stableId(url),
                        name = name,
                        icon = logo,
                        categoryId = group,
                        number = live.size + 1,
                        epgId = attrs["tvg-id"]?.trim()?.takeIf { it.isNotEmpty() },
                        url = url,
                    ),
                )
            }
        }
    }
    return M3uPlaylist(
        live = live,
        liveCategories = liveGroups.map { Category(it, it) },
        movies = movies,
        movieCategories = movieGroups.map { Category(it, it) },
        series = seriesMap.values.toList(),
        seriesCategories = seriesGroups.map { Category(it, it) },
        episodes = episodes,
        epgUrl = epgUrl,
    )
}
