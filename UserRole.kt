package org.example.com.susu.app

import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    USER,
    ADMIN
}