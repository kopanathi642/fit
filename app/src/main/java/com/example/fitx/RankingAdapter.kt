package com.example.fitx // Replace with your actual package name

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RankingAdapter(private val userList: List<RankingUser>) :
    RecyclerView.Adapter<RankingAdapter.RankingViewHolder>() {

    // Helper class to find the views in item_ranking_user.xml
    class RankingViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvRank: TextView = view.findViewById(R.id.tvRankNumber)
        val tvName: TextView = view.findViewById(R.id.tvUserName)
        val tvScore: TextView = view.findViewById(R.id.tvUserScore)
        val imgProfile: ImageView = view.findViewById(R.id.imgUser)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RankingViewHolder {
        // Inflate your custom layout
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ranking_user, parent, false)
        return RankingViewHolder(view)
    }

    override fun onBindViewHolder(holder: RankingViewHolder, position: Int) {
        val user = userList[position]

        // Set the data for this row
        holder.tvRank.text = user.rank.toString()
        holder.tvName.text = user.name
        holder.tvScore.text = user.score.toString()

        // Setting the profile image (ensure you have a placeholder drawable, or remove this line)
        holder.imgProfile.setImageResource(user.profileImageRes)

        // Optional: Change color for Top 3 ranks
        if (user.rank <= 3) {
            holder.tvRank.setTextColor(holder.itemView.context.getColor(android.R.color.holo_orange_light))
        } else {
            holder.tvRank.setTextColor(holder.itemView.context.getColor(android.R.color.white))
        }
    }

    override fun getItemCount() = userList.size
}