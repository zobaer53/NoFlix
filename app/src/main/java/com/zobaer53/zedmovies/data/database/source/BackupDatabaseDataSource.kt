package com.zobaer53.zedmovies.data.database.source

import com.zobaer53.zedmovies.data.database.dao.watch.LastWatchedEpisodeDao
import com.zobaer53.zedmovies.data.database.dao.wishlist.WishlistDao
import com.zobaer53.zedmovies.data.database.model.watch.LastWatchedEpisodeEntity
import com.zobaer53.zedmovies.data.database.model.wishlist.WishlistEntity
import com.zobaer53.zedmovies.data.database.util.zedMoviesDatabaseTransactionProvider
import javax.inject.Inject

/** The user's own rows (wish list, last watched episodes) for backup and restore. */
class BackupDatabaseDataSource @Inject constructor(
    private val wishlistDao: WishlistDao,
    private val lastWatchedEpisodeDao: LastWatchedEpisodeDao,
    private val transactionProvider: zedMoviesDatabaseTransactionProvider
) {
    fun observeWishlist() = wishlistDao.observeAll()
    fun observeLastWatchedEpisodes() = lastWatchedEpisodeDao.observeAll()

    suspend fun getWishlist() = wishlistDao.getAll()
    suspend fun getLastWatchedEpisodes() = lastWatchedEpisodeDao.getAll()

    /**
     * Merges restored rows in one transaction: wish list entries that aren't there yet are added,
     * and each show's episode row is replaced when [resolveEpisode] returns a different row.
     */
    suspend fun merge(
        wishlist: List<WishlistEntity>,
        episodes: List<LastWatchedEpisodeEntity>,
        resolveEpisode: (current: LastWatchedEpisodeEntity?, restored: LastWatchedEpisodeEntity) -> LastWatchedEpisodeEntity
    ) = transactionProvider.runWithTransaction {
        for (entry in wishlist) {
            if (!wishlistDao.isWishlisted(entry.mediaType, entry.networkId)) {
                wishlistDao.insert(entry.copy(id = 0))
            }
        }
        for (restored in episodes) {
            val current = lastWatchedEpisodeDao.get(restored.tvShowId)
            val merged = resolveEpisode(current, restored)
            if (merged != current) lastWatchedEpisodeDao.upsert(merged)
        }
    }
}
