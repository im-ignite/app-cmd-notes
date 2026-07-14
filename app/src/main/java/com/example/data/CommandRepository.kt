package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class CommandRepository(private val commandDao: CommandDao) {
    val allCommands: Flow<List<Command>> = commandDao.getAllCommands()

    suspend fun insert(command: Command) = withContext(Dispatchers.IO) {
        commandDao.insertCommand(command)
    }

    suspend fun update(command: Command) = withContext(Dispatchers.IO) {
        commandDao.updateCommand(command)
    }

    suspend fun deleteById(id: String) = withContext(Dispatchers.IO) {
        commandDao.deleteCommandById(id)
    }
}
