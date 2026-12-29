package com.hurstia.monitor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hurstia.monitor.databinding.FragmentSoonBinding

/** Заглушка «Портфеля». */
class SoonFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        FragmentSoonBinding.inflate(inflater, container, false).root
}
