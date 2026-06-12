package org.example.com.susu.app.repository

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import org.example.com.susu.app.database.UsersTable

class UserRepository {

    fun registerUser(dto: UserRegisterDto): Boolean = transaction {
        val userExists = UsersTable.select { UsersTable.username eq dto.username }.count() > 0
        if (userExists) return@transaction false

        UsersTable.insert {
            it[username] = dto.username
            it[password] = dto.password
            it[email] = dto.email
        }
        true
    }

    fun loginUser(dto: UserLoginDto): Boolean = transaction {
        val userMatch = UsersTable.select {
            (UsersTable.username eq dto.username) and (UsersTable.password eq dto.password)
        }.count() > 0

        userMatch
    }

    fun getAllUsersFromDB(adminId: Int): List<UserResponseDto> = transaction {
        UsersTable.select { UsersTable.id neq adminId }
            .map { row ->
                UserResponseDto(
                    id = row[UsersTable.id].toString().toIntOrNull() ?: 0,
                    username = row[UsersTable.username],
                    email = row[UsersTable.email],
                    role = row[UsersTable.role].toString(),
                    isBlocked = row.getOrNull(UsersTable.isBlocked) ?: false
                )
            }
    }
    fun updateUserBlockStatusInDB(targetUserId: Int, block: Boolean): Boolean = transaction {
        val rowsUpdated = UsersTable.update({ UsersTable.id eq targetUserId }) {
            it[UsersTable.isBlocked] = block
        }
        rowsUpdated > 0
    }
}