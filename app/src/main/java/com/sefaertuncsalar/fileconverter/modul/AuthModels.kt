package com.sefaertuncsalar.fileconverter.modul

data class RegisterRequest(
    val email: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class AuthResponse(
    val accessToken: String,
    val user: UserDto
)

data class UserDto(
    val id: Int,
    val email: String,
    val credits: Int,
    val plan: String,
    val subscriptionEndAt: String?
)
