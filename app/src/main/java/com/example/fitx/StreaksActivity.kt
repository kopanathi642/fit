package com.example.fitx // Replace with your actual package name

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
// import com.google.android.material.floatingactionbutton.FloatingActionButton <-- REMOVED this import

class StreaksActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_streaks) // Ensure XML file is named activity_streaks.xml

        // --- 1. Setup the Recycler View ---
        // This ID (@id/recyclerLeaderboard) exists in your NEW XML, so this works.
        val recyclerView = findViewById<RecyclerView>(R.id.recyclerLeaderboard)

        // --- 2. Create Dummy Data ---
        // (Using the names you requested)
        val rankingList = listOf(
            RankingUser(1, "Sarah Jenkins", 45, R.color.bg_dark_grey),
            RankingUser(2, "Mike Ross", 42, R.color.bg_dark_grey),
            RankingUser(3, "Jessica Pearson", 38, R.color.bg_dark_grey),
            RankingUser(4, "Harvey Specter", 35, R.color.bg_dark_grey),
            RankingUser(5, "Louis Litt", 30, R.color.bg_dark_grey),
            RankingUser(6, "Donna Paulsen", 28, R.color.bg_dark_grey),
            RankingUser(7, "Rachel Zane", 15, R.color.bg_dark_grey),
            RankingUser(8, "Alex Williams", 12, R.color.bg_dark_grey),
            RankingUser(9, "Samantha Wheeler", 10, R.color.bg_dark_grey)
        )

        // --- 3. Connect the Adapter ---
        val adapter = RankingAdapter(rankingList)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        // --- 4. Optional: Set Dynamic Data for the Top Section ---
        // If you want to change the "14" or "My Streaks" programmatically later:
        val tvStreakCount = findViewById<TextView>(R.id.tvStreakCount)
        tvStreakCount.text = "14" // You can change this based on user logic later

        // --- REMOVED FAB CODE ---
        // The previous code looked for R.id.fabAction.
        // Since your new XML does not have that ID, keeping that code caused the crash.
    }
}