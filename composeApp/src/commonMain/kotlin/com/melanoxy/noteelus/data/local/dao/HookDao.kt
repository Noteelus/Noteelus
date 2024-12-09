package com.melanoxy.noteelus.data.local.dao

import androidx.room.Dao
import androidx.room.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.HookEntity

@Dao
interface HookDao {

    @Upsert // update or insert
    suspend fun upsert(hookEntity : HookEntity) : Long



}