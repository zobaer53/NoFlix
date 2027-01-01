package com.zobaer53.zedmovies.domain.model.download

/** What became of a tapped download option. */
enum class DownloadStart {
    Started,

    /** The link stopped handing out the file. */
    LinkDead,

    /** The system's downloader couldn't take it. */
    Failed
}
