package com.emergencymesh.failuermesh.ui

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.emergencymesh.failuermesh.ui.fragments.MessagesFragment
import com.emergencymesh.failuermesh.ui.fragments.NetworkFragment
import com.emergencymesh.failuermesh.ui.fragments.SettingsFragment

class MainPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
    
    override fun getItemCount(): Int = 3

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> MessagesFragment()
            1 -> NetworkFragment()
            2 -> SettingsFragment()
            else -> throw IllegalArgumentException("Invalid position: $position")
        }
    }
} 