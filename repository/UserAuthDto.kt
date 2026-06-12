package org.example.com.susu.app.repository

import kotlinx.serialization.Serializable

@Serializable
data class UserRegisterDto(
    val username: String,
    val password: String,
    val email: String
)

@Serializable
data class UserLoginDto(
    val username: String,
    val password: String
)

@Serializable
data class AuthResponseDto(
    val id: Int,
    val status: String,
    val username: String,
    val role: String
)

@Serializable
data class UserResponseDto(
    val id: Int,
    val username: String,
    val email: String,
    val role: String,
    val isBlocked: Boolean
)

@Serializable
data class BlockUserRequest(
    val adminId: Int,
    val targetUserId: Int,
    val block: Boolean
)