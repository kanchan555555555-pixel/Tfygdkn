package com.example.data

import kotlinx.coroutines.flow.Flow

class VideoHistoryRepository(private val dao: ConvertedVideoDao) {
    val convertedVideos: Flow<List<ConvertedVideoEntity>> = dao.observeAll()

    suspend fun saveConvertedVideo(entity: ConvertedVideoEntity): Long {
        return dao.insert(entity)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }
}
