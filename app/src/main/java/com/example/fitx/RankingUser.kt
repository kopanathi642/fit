package com.example.fitx // Replace with your actual package name

data class RankingUser(
    val rank: Int,
    val name: String,
    val score: Int,
    val profileImageRes: Int // We will use a local drawable ID for now
)