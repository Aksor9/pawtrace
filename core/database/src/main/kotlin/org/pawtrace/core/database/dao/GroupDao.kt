package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.GroupEntity
import org.pawtrace.core.database.entity.GroupMemberEntity
import org.pawtrace.core.database.entity.GroupWithMembers

@Dao
internal interface GroupDao {
    @Transaction
    @Query("SELECT * FROM subject_group ORDER BY name")
    fun observeAll(): Flow<List<GroupWithMembers>>

    @Upsert
    suspend fun upsert(group: GroupEntity)

    @Query("DELETE FROM group_member WHERE groupId = :groupId")
    suspend fun clearMembers(groupId: String)

    @Insert
    suspend fun insertMembers(members: List<GroupMemberEntity>)

    @Query("DELETE FROM subject_group WHERE id = :id")
    suspend fun delete(id: String): Int
}
