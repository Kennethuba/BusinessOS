package com.example.businessos.data.local.dao

import androidx.room.*
import com.example.businessos.data.local.entity.JournalLineEntity

@Dao
interface JournalLineDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLine(line: JournalLineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLines(lines: List<JournalLineEntity>)

    @Query("SELECT * FROM journal_lines WHERE entryId = :entryId ORDER BY rowid ASC")
    suspend fun getByEntry(entryId: String): List<JournalLineEntity>

    @Query("SELECT l.* FROM journal_lines l JOIN journal_entries e ON e.id = l.entryId WHERE l.accountId = :accountId ORDER BY e.date ASC, e.createdAt ASC, l.rowid ASC")
    suspend fun getByAccount(accountId: String): List<JournalLineEntity>

    @Query("UPDATE journal_lines SET accountId = :accountId WHERE id = :id")
    suspend fun moveLine(id: String, accountId: String)
}
