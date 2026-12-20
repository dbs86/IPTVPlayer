package com.david.iptvplayer.data.model

data class Category(val id: String, val name: String)
data class LiveChannel(val id: String, val name: String, val icon: String, val categoryId: String, val number: Int, val epgId: String)
data class Movie(val id: String, val name: String, val poster: String, val categoryId: String, val rating: String, val extension: String, val added: Long, val plot: String = "")
data class Series(val id: String, val name: String, val poster: String, val categoryId: String, val rating: String, val plot: String, val added: Long)
data class Episode(val id: String, val season: Int, val number: Int, val title: String, val plot: String, val extension: String)
data class SeriesDetail(val episodes: List<Episode>, val plot: String, val cast:String="", val backdrop:String="")
data class MovieDetailData(val plot:String,val cast:String,val director:String,val backdrop:String,val duration:String)
data class Programme(val title: String, val start: Long, val end: Long, val description: String = "")
data class ProgrammeHit(val channel: LiveChannel, val programme: Programme)
data class Catalogue(
    val liveCategories: List<Category> = emptyList(), val liveChannels: List<LiveChannel> = emptyList(),
    val movieCategories: List<Category> = emptyList(), val movies: List<Movie> = emptyList(),
    val seriesCategories: List<Category> = emptyList(), val series: List<Series> = emptyList()
)
data class PlayItem(val id: String, val title: String, val url: String, val artwork: String = "", val fallback: String? = null, val channelNumber: Int = 0, val seriesId: String = "")
data class Playback(val items: List<PlayItem>, val index: Int, val live: Boolean, val channels:List<LiveChannel> = emptyList())
data class ResumeEntry(val id: String, val title: String, val artwork: String, val position: Long, val duration: Long, val seriesId: String)

internal class ChannelQueue(
    private val channels:List<LiveChannel>,
    private val resolve:(LiveChannel)->PlayItem
) : AbstractList<PlayItem>() {
    override val size get()=channels.size
    override fun get(index:Int)=resolve(channels[index])
}
